package com.kithnest.app.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.kithnest.app.db.CustomField
import com.kithnest.app.db.DiaryDatabase
import com.kithnest.app.db.GiftIdea
import com.kithnest.app.db.ImportantDate
import com.kithnest.app.db.Meeting
import com.kithnest.app.db.Person
import com.kithnest.app.db.Tag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Everything the screens need, read from and written to the encrypted database. */
class DiaryRepository(db: DiaryDatabase) {
    private val q = db.personQueries
    private val ctx = Dispatchers.Default

    fun people(search: String, tagId: Long?): Flow<List<Person>> = when {
        tagId != null -> q.peopleWithTag(tagId).asFlow().mapToList(ctx)
        search.isNotBlank() -> q.searchPeople(search.trim()).asFlow().mapToList(ctx)
        else -> q.allPeople().asFlow().mapToList(ctx)
    }

    fun person(id: Long): Flow<Person?> = q.personById(id).asFlow().mapToOneOrNull(ctx)
    fun allTags(): Flow<List<Tag>> = q.allTags().asFlow().mapToList(ctx)
    fun tagsFor(personId: Long): Flow<List<Tag>> = q.tagsForPerson(personId).asFlow().mapToList(ctx)
    fun datesFor(personId: Long): Flow<List<ImportantDate>> = q.datesForPerson(personId).asFlow().mapToList(ctx)
    fun meetingsFor(personId: Long): Flow<List<Meeting>> = q.meetingsForPerson(personId).asFlow().mapToList(ctx)
    fun fieldsFor(personId: Long): Flow<List<CustomField>> = q.fieldsForPerson(personId).asFlow().mapToList(ctx)

    /** Every important date plus each person's birthday, sorted by how soon it comes round. */
    fun upcoming(): Flow<List<UpcomingDate>> {
        val dates = q.allDatesWithPerson().asFlow().mapToList(ctx)
        val people = q.allPeople().asFlow().mapToList(ctx)
        return combine(dates, people) { rows, people ->
            val fromDates = rows.map { UpcomingDate(it.personId, it.personName, it.label, it.date) }
            val birthdays = people.mapNotNull { p ->
                p.birthday?.takeIf { DateText.isValid(it) }?.let { UpcomingDate(p.id, p.name, "Birthday", it) }
            }
            (fromDates + birthdays)
                .filter { DateText.isValid(it.date) }
                .sortedBy { daysUntilNext(it.date) }
        }
    }

    fun savePerson(draft: PersonDraft): Long {
        val now = nowMillis()
        var id = draft.id ?: 0L
        q.transaction {
            if (draft.id == null) {
                q.insertPerson(
                    draft.name.trim(), draft.nickname.orNull(), draft.avatarEmoji.orNull(), draft.avatarColor.toLong(),
                    draft.birthday.orNull(), draft.heightCm.trim().toLongOrNull(), draft.metWhere.orNull(),
                    draft.metOn.orNull(), draft.phone.orNull(), draft.likes.orNull(), draft.dislikes.orNull(),
                    draft.notes.orNull(), draft.checkInDays.trim().toLongOrNull(), draft.contactKey, now, now,
                )
                id = q.lastInsertedId().executeAsOne()
            } else {
                q.updatePerson(
                    draft.name.trim(), draft.nickname.orNull(), draft.avatarEmoji.orNull(), draft.avatarColor.toLong(),
                    draft.birthday.orNull(), draft.heightCm.trim().toLongOrNull(), draft.metWhere.orNull(),
                    draft.metOn.orNull(), draft.phone.orNull(), draft.likes.orNull(), draft.dislikes.orNull(),
                    draft.notes.orNull(), draft.checkInDays.trim().toLongOrNull(), now, draft.id,
                )
            }
            q.clearTagsForPerson(id)
            draft.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.forEach { name ->
                q.insertTag(name)
                val tag = q.tagByName(name).executeAsOne()
                q.addTagToPerson(id, tag.id)
            }
            q.deleteUnusedTags()
        }
        return id
    }

    fun deletePerson(id: Long) = q.transaction {
        q.deletePerson(id)
        q.deleteUnusedTags()
    }

    fun addDate(personId: Long, label: String, date: String, yearly: Boolean = true) =
        q.insertDate(personId, label.trim(), DateText.normalize(date), if (yearly) 1L else 0L, 1L)

    fun deleteDate(id: Long) = q.deleteDate(id)
    fun addMeeting(personId: Long, text: String) = q.insertMeeting(personId, todayIso(), text.trim())
    fun deleteMeeting(id: Long) = q.deleteMeeting(id)
    fun addField(personId: Long, label: String, value: String) = q.insertField(personId, label.trim(), value.trim())
    fun deleteField(id: Long) = q.deleteField(id)

    // Photos --------------------------------------------------------------
    fun setPhoto(personId: Long, jpeg: ByteArray?) = q.setAvatarPhoto(jpeg, nowMillis(), personId)

    /** Saves the 3D avatar choices, and a picture of it to use as the profile photo. */
    fun setAvatar3d(personId: Long, spec: Avatar3D, snapshot: ByteArray?) =
        q.setAvatar3d(spec.encode(), snapshot, nowMillis(), personId)

    // Gift ideas ----------------------------------------------------------
    fun giftsFor(personId: Long): Flow<List<GiftIdea>> = q.giftsForPerson(personId).asFlow().mapToList(ctx)
    fun addGift(personId: Long, text: String) = q.insertGift(personId, text.trim())
    fun setGiftGiven(id: Long, given: Boolean) = q.setGiftGiven(if (given) 1L else 0L, id)
    fun deleteGift(id: Long) = q.deleteGift(id)

    // Family and friend links --------------------------------------------
    fun linksFor(personId: Long): Flow<List<PersonLink>> =
        q.relationsOf(personId).asFlow().mapToList(ctx).map { rows ->
            rows.map { PersonLink(it.id, it.label, it.linkedId, it.linkedName, it.outgoing == 1L) }
        }
    fun addLink(personId: Long, otherId: Long, label: String) = q.insertRelation(personId, otherId, label.trim())
    fun deleteLink(id: Long) = q.deleteRelation(id)

    // Contact import -------------------------------------------------------
    fun importedContactKeys(): Set<String> = q.importedContactKeys().executeAsList().filter { it.isNotEmpty() }.toSet()

    fun importContacts(contacts: List<PhoneContact>): Int {
        val existing = importedContactKeys()
        var count = 0
        contacts.filter { it.key !in existing }.forEach { c ->
            savePerson(
                PersonDraft(
                    name = c.name, phone = c.phone.orEmpty(),
                    birthday = c.birthday?.takeIf { DateText.isValid(it) }.orEmpty(),
                    avatarColor = c.name.length, contactKey = c.key, tags = listOf("contacts"),
                )
            )
            count++
        }
        return count
    }

    // Before you meet ----------------------------------------------------
    fun lastMeeting(personId: Long): Meeting? = q.lastMeeting(personId).executeAsOneOrNull()

    // Keep-in-touch nudges (used by the reminder job) ----------------------
    fun peopleDueForCheckIn(): List<CheckIn> = q.peopleToCheckIn().executeAsList().mapNotNull { row ->
        val every = row.checkInDays ?: return@mapNotNull null
        val since = row.lastMet?.let { daysSince(it) } ?: daysSinceMillis(row.createdAt)
        if (since >= every) CheckIn(row.id, row.name, since) else null
    }

    /** Snapshot of upcoming dates for the reminder job (not a Flow). */
    fun upcomingNow(): List<UpcomingDate> {
        val fromDates = q.allDatesWithPerson().executeAsList()
            .filter { it.remind == 1L }
            .map { UpcomingDate(it.personId, it.personName, it.label, it.date) }
        val birthdays = q.allPeople().executeAsList().mapNotNull { p ->
            p.birthday?.takeIf { DateText.isValid(it) }?.let { UpcomingDate(p.id, p.name, "Birthday", it) }
        }
        return (fromDates + birthdays).filter { DateText.isValid(it.date) }
    }

    private fun String.orNull(): String? = trim().ifEmpty { null }
}

data class UpcomingDate(val personId: Long, val personName: String, val label: String, val date: String) {
    val daysAway: Int get() = daysUntilNext(date)
}

/** What the add/edit form holds before it is saved. */
data class PersonDraft(
    val id: Long? = null,
    val name: String = "",
    val nickname: String = "",
    val avatarEmoji: String = "",
    val avatarColor: Int = 0,
    val birthday: String = "",
    val heightCm: String = "",
    val metWhere: String = "",
    val metOn: String = "",
    val phone: String = "",
    val likes: String = "",
    val dislikes: String = "",
    val notes: String = "",
    val checkInDays: String = "",
    val contactKey: String? = null,
    val tags: List<String> = emptyList(),
) {
    companion object {
        fun from(p: Person, tags: List<Tag>) = PersonDraft(
            id = p.id, name = p.name, nickname = p.nickname.orEmpty(), avatarEmoji = p.avatarEmoji.orEmpty(),
            avatarColor = p.avatarColor.toInt(), birthday = p.birthday.orEmpty(), heightCm = p.heightCm?.toString().orEmpty(),
            metWhere = p.metWhere.orEmpty(), metOn = p.metOn.orEmpty(), phone = p.phone.orEmpty(),
            likes = p.likes.orEmpty(), dislikes = p.dislikes.orEmpty(), notes = p.notes.orEmpty(),
            checkInDays = p.checkInDays?.toString().orEmpty(), contactKey = p.contactKey,
            tags = tags.map { it.name },
        )
    }
}

data class PersonLink(
    val id: Long,
    val label: String,
    val linkedId: Long,
    val linkedName: String,
    /** true: "<this person>'s <label> is <linked>". false: "<this person> is <linked>'s <label>". */
    val outgoing: Boolean,
)

/** A contact read from the phone's address book. */
data class PhoneContact(val key: String, val name: String, val phone: String?, val birthday: String?)

data class CheckIn(val personId: Long, val name: String, val daysSinceMet: Int)
