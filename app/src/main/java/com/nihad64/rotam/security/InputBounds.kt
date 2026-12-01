package com.nihad64.rotam.security
import java.io.InputStream
import java.io.ByteArrayOutputStream
object InputBounds {
 fun read(input:InputStream,limit:Int):ByteArray{val output=ByteArrayOutputStream();val buffer=ByteArray(8192);while(true){val n=input.read(buffer);if(n<0)break;require(output.size()+n<=limit){"Yanıt boyut sınırını aşıyor."};output.write(buffer,0,n)};return output.toByteArray()}
 fun json(raw:String,limit:Int=20*1024*1024){
  require(raw.length<=limit&&raw.toByteArray(Charsets.UTF_8).size<=limit){"JSON boyut sınırını aşıyor."}
  var depth=0;var containers=0;var quoted=false;var escaped=false
  for(c in raw){if(quoted){if(escaped)escaped=false else if(c=='\\')escaped=true else if(c=='"')quoted=false}else when(c){'"'->quoted=true;'[','{'->{depth++;containers++;require(depth<=64&&containers<=250000){"JSON iç içe sınırını aşıyor."}};']','}'->depth--}}
 }
}
