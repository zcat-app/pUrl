"""Independent bounded byte parser; never loads or transforms classes. ASCII type tokens only; raw modified UTF8 string bytes preserved."""
class Reader:
 def __init__(self,b):self.b=b;self.p=0
 def n(self,n):
  assert self.p+n<=len(self.b);v=self.b[self.p:self.p+n];self.p+=n;return v
 def u1(self):return self.n(1)[0]
 def u2(self):return int.from_bytes(self.n(2),'big')
 def u4(self):return int.from_bytes(self.n(4),'big')
def parse(body):
 r=Reader(body);assert r.u4()==0xcafebabe
 minor,major=r.u2(),r.u2();cp=[None]*r.u2();i=1
 while i<len(cp):
  tag=r.u1()
  if tag==1:cp[i]=(tag,r.n(r.u2()))
  elif tag in (3,4):cp[i]=(tag,r.n(4))
  elif tag in (5,6):cp[i]=(tag,r.n(8));i+=1
  elif tag in (7,8,16,19,20):cp[i]=(tag,r.u2())
  elif tag in (9,10,11,12,17,18):cp[i]=(tag,r.u2(),r.u2())
  elif tag==15:cp[i]=(tag,r.u1(),r.u2())
  else:raise ValueError(tag)
  i+=1
 # ASCII tokens scanned in raw modified-UTF8 bytes, not lossy semantic rewriting.
 u=lambda i:cp[i][1].decode('utf-8',errors='backslashreplace')
 cls=lambda i:u(cp[i][1]) if i else None
 flags,name,parent=r.u2(),cls(r.u2()),cls(r.u2());interfaces=[cls(r.u2())for _ in range(r.u2())]
 def attrs():
  items=[]
  for _ in range(r.u2()):
   a=u(r.u2());payload=r.n(r.u4());items.append({'name':a,'bytes':len(payload)})
   if a=='Code':
    cr=Reader(payload);cr.u2();cr.u2();cr.n(cr.u4());cr.n(8*cr.u2())
    for _ in range(cr.u2()):
     nested=u(cr.u2());data=cr.n(cr.u4());items.append({'name':'Code/'+nested,'bytes':len(data)})
    assert cr.p==len(payload)
  return items
 def members():
  items=[]
  for _ in range(r.u2()):
   f,n,d=r.u2(),u(r.u2()),u(r.u2());a=attrs();items.append({'access':f,'name':n,'descriptor':d,'attributes':a})
  return items
 fields,methods=members(),members();attributes=attrs();assert r.p==len(body)
 strings=[u(x[1])for x in cp if x and x[0]==8]
 refs=[]
 for x in cp:
  if x and x[0]in(9,10,11):
   nt=cp[x[2]];refs.append({'kind':x[0],'owner':cls(x[1]),'name':u(nt[1]),'descriptor':u(nt[2])})
 return {'cp_classes':[cls(i) for i,x in enumerate(cp) if x and x[0]==7], 'cp_descriptors':[u(x[2]) for x in cp if x and x[0]==12], 'string_bytes_hex':[cp[x[1]][1].hex() for x in cp if x and x[0]==8], 'name':name,'major':major,'access':flags,'parent':parent,'interfaces':interfaces,
  'fields':fields,'methods':methods,'attributes':attributes,'strings':strings,'refs':refs,
  'utf_needles':[u(i)for i,x in enumerate(cp)if x and x[0]==1 and b'bouncycastle' in x[1].lower()]}
