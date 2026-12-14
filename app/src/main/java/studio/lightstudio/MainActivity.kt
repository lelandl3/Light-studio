package studio.lightstudio
import android.os.Bundle
import android.net.wifi.WifiManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.*
import org.json.JSONArray
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import kotlin.math.*
import kotlin.random.Random

class MainActivity: ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  setContent { MaterialTheme { Screen() } }
 }
 @Composable fun Screen() {
  val scope=rememberCoroutineScope()
  var ip by remember { mutableStateOf("") }
  var log by remember { mutableStateOf("Ready") }
  var devices by remember { mutableStateOf(listOf<String>()) }
  var brightness by remember { mutableFloatStateOf(70f) }
  var job by remember { mutableStateOf<Job?>(null) }
  var interval by remember { mutableFloatStateOf(1500f) }
  var effect by remember { mutableStateOf("Candy cane") }
  var zones by remember { mutableFloatStateOf(10f) }
  var zone by remember { mutableFloatStateOf(1f) }
  var density by remember { mutableFloatStateOf(20f) }
  var base by remember { mutableFloatStateOf(35f) }
  var peak by remember { mutableFloatStateOf(100f) }
  var speed by remember { mutableFloatStateOf(45f) }
  var verified by remember(ip, zones) { mutableStateOf(false) }
  var preview by remember { mutableStateOf(List(16){0.35f}) }
  val valid=ip.matches(Regex("^(?:[0-9]{1,3}\\.){3}[0-9]{1,3}$")) && ip.split('.').all { (it.toIntOrNull() ?: -1) in 0..255 }
  fun packet(cmd:String,data:JSONObject)=JSONObject().put("msg",JSONObject().put("cmd",cmd).put("data",data)).toString()
  suspend fun send(cmd:String,data:JSONObject,target:String=ip) {
   try { withContext(Dispatchers.IO) { DatagramSocket().use { s -> val b=packet(cmd,data).toByteArray(); s.send(DatagramPacket(b,b.size,InetAddress.getByName(target),4003)) } }; log="Sent "+cmd+" (UDP, not acknowledged)" } catch(e:CancellationException){throw e} catch(e:Exception){log=e.message ?: "Error"}
  }
  suspend fun color(r:Int,g:Int,b:Int,target:String=ip)=send("colorwc",JSONObject().put("color",JSONObject().put("r",r).put("g",g).put("b",b)).put("colorTemInKelvin",0),target)
  fun frame(index:Int,r:Int,g:Int,b:Int):String {
   val a=ByteArray(20); a[0]=0x33; a[1]=5; a[2]=0x15; a[3]=1; a[4]=r.toByte(); a[5]=g.toByte(); a[6]=b.toByte(); a[12+index/8]=(1 shl (index%8)).toByte(); a[19]=a.take(19).fold(0){acc,v->acc xor (v.toInt() and 255)}.toByte(); return Base64.encodeToString(a,Base64.NO_WRAP)
  }
  suspend fun segments(frames:List<String>,target:String=ip){send("ptReal",JSONObject().put("command",JSONArray(frames)),target)}
  fun stop(){job?.cancel();job=null}
  Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
   Text("Light Studio",style=MaterialTheme.typography.headlineLarge)
   Text("H80C5 • LAN diagnostic")
   Text("Enable LAN Control in Govee Home. Use the same Wi-Fi.")
   Button(onClick={scope.launch {
    log="Scanning..."
    try {
     devices=withContext(Dispatchers.IO) {
      val wifi=applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
      val lock=wifi.createMulticastLock("lightstudio");lock.acquire()
      try {
       val found=mutableListOf<String>()
       DatagramSocket(4002).use { s ->
        s.soTimeout=500
        val b=packet("scan",JSONObject().put("account_topic","reserve")).toByteArray()
        s.send(DatagramPacket(b,b.size,InetAddress.getByName("239.255.255.250"),4001))
        val until=System.currentTimeMillis()+3500
        while(System.currentTimeMillis()<until) {
         try { val p=DatagramPacket(ByteArray(4096),4096);s.receive(p);val d=JSONObject(String(p.data,0,p.length)).getJSONObject("msg").getJSONObject("data");val addr=d.optString("ip",p.address.hostAddress ?: "");val entry=addr+" • "+d.optString("sku");if(addr.isNotBlank() && entry !in found)found.add(entry) } catch(_:SocketTimeoutException){} catch(_:org.json.JSONException){}
        }
       };found
      } finally {lock.release()}
     };log="Found "+devices.size+" devices"
    } catch(e:Exception){log=e.message ?: "Scan failed"}
   }}) {Text("Scan Wi-Fi")}
   devices.forEach { d -> OutlinedButton(onClick={stop();ip=d.substringBefore(" • ")}){Text(d)} }
   OutlinedTextField(value=ip,onValueChange={stop();ip=it.trim()},label={Text("Device IPv4 address")},singleLine=true)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Button(enabled=valid,onClick={scope.launch{send("turn",JSONObject().put("value",1))}}){Text("On")}
    Button(enabled=valid,onClick={stop();scope.launch{send("turn",JSONObject().put("value",0))}}){Text("Off")}
   }
   Text("Brightness "+brightness.toInt()+"%")
   Slider(value=brightness,onValueChange={brightness=it},valueRange=1f..100f,enabled=valid,onValueChangeFinished={scope.launch{send("brightness",JSONObject().put("value",brightness.toInt()))}})
   Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
    listOf("Red" to listOf(255,0,0),"Green" to listOf(0,255,0),"Blue" to listOf(0,0,255)).forEach{(name,rgb)->OutlinedButton(enabled=valid,onClick={stop();scope.launch{color(rgb[0],rgb[1],rgb[2])}}){Text(name)}}
   }
   Text("Whole-strand animation sampler")
   listOf("Candy cane","Evergreen","Winter blue").forEach { e -> Row { RadioButton(selected=effect==e,onClick={effect=e});Text(e,Modifier.padding(top=12.dp)) } }
   Text("Interval "+interval.toInt()+" ms")
   Slider(value=interval,onValueChange={interval=it},valueRange=1000f..5000f)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Button(enabled=valid,onClick={stop();val target=ip;val wait=interval.toLong();val colors=when(effect){"Evergreen"->listOf(listOf(10,145,49),listOf(235,178,41));"Winter blue"->listOf(listOf(38,118,255),listOf(195,229,255));else->listOf(listOf(245,23,42),listOf(255,245,226))};job=scope.launch{while(isActive){for(c in colors){color(c[0],c[1],c[2],target);delay(wait)}}}}){Text("Start")}
    OutlinedButton(onClick={stop()}){Text("Stop")}
   }
   HorizontalDivider()
   Text("Twinkle Lab • experimental",style=MaterialTheme.typography.headlineSmall)
   Text("First set the strand blue, then test one red segment. Confirm only if a separate area changes.")
   Text("Test segment "+zone.toInt()+" / "+zones.toInt())
   Slider(value=zones,onValueChange={stop();zones=it;zone=zone.coerceAtMost(it)},valueRange=2f..16f,steps=13)
   Slider(value=zone,onValueChange={zone=it},valueRange=1f..zones,steps=(zones.toInt()-2).coerceAtLeast(0))
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    OutlinedButton(enabled=valid,onClick={stop();scope.launch{color(0,0,180)}}){Text("Blue base")}
    Button(enabled=valid,onClick={stop();scope.launch{segments(listOf(frame(zone.toInt()-1,255,0,0)))}}){Text("Test red")}
   }
   Row { Checkbox(checked=verified,onCheckedChange={verified=it;if(!it)stop()});Text("Independent segments confirmed",Modifier.padding(top=12.dp)) }
   Text("Warm white twinkle")
   Text("Base brightness "+base.toInt()+"%")
   Slider(value=base,onValueChange={base=it},valueRange=5f..80f)
   Text("Peak brightness "+peak.toInt()+"%")
   Slider(value=peak,onValueChange={peak=it},valueRange=80f..100f)
   Text("Density "+density.toInt()+"%")
   Slider(value=density,onValueChange={density=it},valueRange=5f..60f)
   Text("Speed "+speed.toInt()+"%")
   Slider(value=speed,onValueChange={speed=it},valueRange=0f..100f)
   LaunchedEffect(base,peak,density,speed,zones){
    val n=zones.toInt();val phase=DoubleArray(n){Random.nextDouble()};val period=DoubleArray(n){Random.nextDouble(3.0,8.0)}
    val start=System.nanoTime()
    while(isActive){
     val t=(System.nanoTime()-start)/1e9*(0.35+speed/45.0)
     preview=List(n){i->val p=(t/period[i]+phase[i])%1.0;val d=density/100.0;val a=if(p<d) sin(PI*p/d).pow(2) else 0.0;(base/100+(peak-base)/100*a).toFloat()}
     delay(100)
    }
   }
   preview.chunked(8).forEach { line -> Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){line.forEach{v->Box(Modifier.size(24.dp).background(Color(1f*v,0.82f*v,0.48f*v),CircleShape))}} }
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Button(enabled=valid && verified,onClick={stop();val target=ip;job=scope.launch{
     while(isActive){
      val frames=preview.mapIndexed{i,v->frame(i,(255*v).toInt(),(209*v).toInt(),(138*v).toInt())}
      segments(frames,target);delay(200)
     }
    }}){Text("Start twinkle")}
    OutlinedButton(onClick={stop();if(valid)scope.launch{color(255,209,138)}}){Text("Stop / reset")}
   }
   Text("Preview is simulated. Physical effect uses up to 16 segments, not verified individual bulbs. Keep app open.")
   Text("Diagnostic: "+log)
   Text("Individual LED and zone control are not verified for this model.")
  }
 }
}
