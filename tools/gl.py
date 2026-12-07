import json, os, struct, numpy as np
CT={5120:np.int8,5121:np.uint8,5122:np.int16,5123:np.uint16,5125:np.uint32,5126:np.float32}
NC={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}
class G:
    def __init__(s,path):
        s.path=path; s.dir=os.path.dirname(path); s.j=json.load(open(path))
        s.bufs=[open(os.path.join(s.dir,b['uri']),'rb').read() for b in s.j['buffers']]
    def acc(s,i):
        a=s.j['accessors'][i]; bv=s.j['bufferViews'][a['bufferView']]
        n=NC[a['type']]; dt=np.dtype(CT[a['componentType']])
        off=bv.get('byteOffset',0)+a.get('byteOffset',0)
        stride=bv.get('byteStride',0); cnt=a['count']
        if stride and stride!=n*dt.itemsize:
            raw=np.frombuffer(s.bufs[bv['buffer']],dtype=np.uint8,count=stride*(cnt-1)+n*dt.itemsize,offset=off)
            out=np.empty((cnt,n),dt)
            for k in range(cnt): out[k]=np.frombuffer(raw[k*stride:k*stride+n*dt.itemsize].tobytes(),dt)
            return out
        arr=np.frombuffer(s.bufs[bv['buffer']],dtype=dt,count=cnt*n,offset=off).reshape(cnt,n)
        if a.get('normalized'): arr=arr.astype(np.float32)/np.iinfo(dt).max
        return arr
    def joint_world(s,name):
        sk=s.j['skins'][0]; ibm=s.acc(sk['inverseBindMatrices']).reshape(-1,4,4)
        for k,ji in enumerate(sk['joints']):
            if s.j['nodes'][ji].get('name')==name:
                return np.linalg.inv(ibm[k].T)  # column-major
        return None
    def joint_index(s,name):
        sk=s.j['skins'][0]
        for k,ji in enumerate(sk['joints']):
            if s.j['nodes'][ji].get('name')==name: return k
