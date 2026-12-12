package com.kithnest.app

import android.content.Context
import android.graphics.Bitmap
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.Colors
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Skybox
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import com.kithnest.app.data.Avatar3D
import com.kithnest.app.data.Avatar3DController
import com.kithnest.app.data.Avatar3DRenderer
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Draws the avatar with Google's Filament engine, entirely on the phone. */
class FilamentAvatarRenderer : Avatar3DRenderer {
    @Composable
    override fun View(spec: Avatar3D, controller: Avatar3DController, modifier: Modifier) {
        val holder = remember { arrayOfNulls<AvatarStage>(1) }
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    val stage = AvatarStage(ctx, tv)
                    holder[0] = stage
                    controller.snapshot = { stage.snapshot() }
                }
            },
            update = { holder[0]?.show(spec) },
            onRelease = { holder[0]?.release(); holder[0] = null; controller.snapshot = null },
        )
    }
}

private class AvatarStage(private val context: Context, private val textureView: TextureView) : Choreographer.FrameCallback {
    private val viewer: ModelViewer
    private val materialProvider: UbershaderProvider
    private val assetLoader: AssetLoader
    private val resourceLoader: ResourceLoader
    private val loaded = linkedMapOf<String, FilamentAsset>()
    private var running = true
    private var released = false
    private var sun = 0

    init {
        Utils.init()
        val manipulator = Manipulator.Builder()
            .targetPosition(0f, 1.45f, 0f)
            .orbitHomePosition(0f, 1.55f, 1.5f)
            .zoomSpeed(0.03f)
            .orbitSpeed(0.006f, 0.006f)
            .build(Manipulator.Mode.ORBIT)
        viewer = ModelViewer(textureView, manipulator = manipulator)
        textureView.setOnTouchListener(viewer)
        val engine = viewer.engine
        materialProvider = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
        resourceLoader = ResourceLoader(engine)
        viewer.scene.skybox = Skybox.Builder().color(1.0f, 0.945f, 0.886f, 1f).build(engine)
        // Soft, even light from all around (no image file needed) plus a key light.
        viewer.scene.indirectLight = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(1f, 1f, 1f))
            .intensity(32_000f)
            .build(engine)
        sun = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1f, 0.97f, 0.92f)
            .intensity(70_000f)
            .direction(-0.4f, -0.6f, -1f)
            .castShadows(false)
            .build(engine, sun)
        viewer.scene.addEntity(sun)
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        assetLoader.gc()
        viewer.render(frameTimeNanos)
    }

    /** Loads the parts this look needs, drops the ones it doesn't, and applies the colours. */
    fun show(spec: Avatar3D) {
        val wanted = spec.parts()
        (loaded.keys - wanted.toSet()).forEach { key ->
            loaded.remove(key)?.let { viewer.scene.removeEntities(it.entities); assetLoader.destroyAsset(it) }
        }
        wanted.filter { it !in loaded }.forEach { key ->
            val asset = load("avatar/$key.glb") ?: return@forEach
            viewer.scene.addEntities(asset.entities)
            loaded[key] = asset
        }
        val skin = Avatar3D.SkinTones.getOrElse(spec.skin) { Avatar3D.SkinTones[0] }
        val hair = Avatar3D.HairColors.getOrElse(spec.hairColor) { Avatar3D.HairColors[0] }
        loaded.values.forEach { asset ->
            asset.instance.materialInstances.forEach { mi ->
                when (mi.name) {
                    "Skin" -> mi.setParameter("baseColorFactor", Colors.RgbaType.SRGB, skin[0], skin[1], skin[2], 1f)
                    "Hair" -> mi.setParameter("baseColorFactor", Colors.RgbaType.SRGB, hair[0], hair[1], hair[2], 1f)
                }
            }
        }
    }

    private fun load(path: String): FilamentAsset? = runCatching {
        val bytes = context.assets.open(path).use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        val asset = assetLoader.createAsset(buffer) ?: return null
        resourceLoader.loadResources(asset)
        asset.releaseSourceData()
        asset
    }.getOrNull()

    /** A square picture of the avatar as shown, as JPEG, to use as the profile photo. */
    fun snapshot(): ByteArray? {
        val bmp = textureView.bitmap ?: return null
        val side = minOf(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, 512, 512, true)
        return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }

    fun release() {
        if (released) return
        released = true
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        val engine = viewer.engine
        // ModelViewer destroys the engine on detach; only touch Filament objects if still alive.
        runCatching { engine.nativeObject }.onSuccess {
            loaded.values.forEach {
                viewer.scene.removeEntities(it.entities)
                assetLoader.destroyAsset(it)
            }
            assetLoader.destroy()
            materialProvider.destroyMaterials()
            materialProvider.destroy()
            resourceLoader.destroy()
            viewer.scene.remove(sun)
            engine.destroyEntity(sun)
            EntityManager.get().destroy(sun)
        }
        loaded.clear()
    }
}
