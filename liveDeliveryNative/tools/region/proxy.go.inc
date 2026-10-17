// PurlReadInto is a private collector extension, absent from the Java Source API.
// C borrows pointer-free Go byte memory synchronously; neither C nor Java retains it.
func (p *proxydeliverycore_Source) PurlReadInto(operation, sourceGeneration, offset int64, destination []byte) (int, error) {
 if len(destination)==0 || len(destination)>32768 { return -1,nil }
 res := C.purl_Source_read_region(C.int32_t(p.Bind_proxy_refnum__()), C.int64_t(operation), C.int64_t(sourceGeneration), C.int64_t(offset), fromSlice(destination,false))
 runtime.KeepAlive(destination)
 var err error
 ref := _seq.FromRefNum(int32(res.exception))
 if ref != nil {
  if res.exception < 0 { err=ref.Get().(error) } else { err=(*proxy_error)(ref) }
 }
 return int(res.count),err
}
