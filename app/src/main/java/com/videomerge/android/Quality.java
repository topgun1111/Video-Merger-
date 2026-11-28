package com.videomerge.android;
import java.util.*;
/** Pure command planner; no Android dependencies. */
public final class Quality {
 public static final String[] MODES={"Strict packet copy", "Smart / Auto", "Clone source bitrate", "Clone source CRF", "CPU H.264", "CPU HEVC", "Hardware H.264", "Hardware HEVC", "True lossless FFV1", "Auto — Highest Source Quality", "Smart Lossless Merge"};
 public static final int AUTO=9, SMART_LOSSLESS=10;
 public static final class Video {
  public String codec="h264",pix="yuv420p",fps="30/1",audioCodec="",transfer="",colorSpace="",primaries="",range="",sar="1:1",fieldOrder="progressive";
  public int width,height,rotation,channels,audioRate; public long bitrate,audioBitrate; public double duration; public boolean extra; public Integer crf;
  public int orientedWidth(int manual){return Math.floorMod(rotation+manual,180)==90?height:width;}
  public int orientedHeight(int manual){return Math.floorMod(rotation+manual,180)==90?width:height;}
 }
 public static final class Plan {
  public int width,height,mode,crf,reference; public boolean hardware; public long bitrate,audioBitrate; public int audioRate,channels; public boolean audio; public String codec,pix,fps,transfer,colorSpace,primaries,range;
 }
 public static Plan plan(List<Video> v,List<Integer> rotations,int mode,int ref,int cap,Integer override,boolean hardwareFallback){
  if(v.isEmpty()||v.size()!=rotations.size()||ref<0||ref>=v.size()||mode<0||mode>=MODES.length||cap<0)throw new IllegalArgumentException("Invalid selection");
  if(override!=null&&(override<1||override>51))throw new IllegalArgumentException("CRF must be 1–51");
  if(mode==SMART_LOSSLESS)throw new IllegalArgumentException("Smart lossless does not encode video");
  if(mode==AUTO)return highest(v,rotations,cap,override,hardwareFallback);
  Plan p=new Plan();p.mode=mode;p.reference=ref;Video r=v.get(ref); boolean clone=mode==2||mode==3; boolean loss=mode==8;
  if(r.width<2||r.height<2||r.duration<=0)throw new IllegalArgumentException("Invalid source metadata");
  if(clone&&cap!=0)throw new IllegalArgumentException("Clone requires original resolution; choose Original");
  if(loss&&cap!=0)throw new IllegalArgumentException("Lossless mode cannot resize");
  p.width=r.orientedWidth(rotations.get(ref));p.height=r.orientedHeight(rotations.get(ref));
  double maxF=0; String maxFps=r.fps;
  for(int i=0;i<v.size();i++){Video x=v.get(i);int w=x.orientedWidth(rotations.get(i)),h=x.orientedHeight(rotations.get(i));if(w<2||h<2||x.duration<=0)throw new IllegalArgumentException("Invalid clip metadata");
   if(loss){p.width=Math.max(p.width,w);p.height=Math.max(p.height,h);}else if(!clone&&(long)w*h>(long)p.width*p.height){p.width=w;p.height=h;}
   if(Double.isFinite(rate(x.fps))&&rate(x.fps)>maxF){maxF=rate(x.fps);maxFps=x.fps;}p.audio|=x.channels>0;
   if(x.extra&&loss)throw new IllegalArgumentException("Extra streams not supported in FFV1 mode");
   if(loss&&(!x.pix.equals(r.pix)||x.channels!=r.channels||x.audioRate!=r.audioRate||!x.sar.equals("1:1")||!x.fieldOrder.equals("progressive")||!x.transfer.equals(r.transfer)||!x.range.equals(r.range)||!x.primaries.equals(r.primaries)||!x.colorSpace.equals(r.colorSpace)))throw new IllegalArgumentException("Lossless requires compatible pixel formats, color, progressive square-pixel video and audio layouts");
   if((loss||clone)&&("smpte2084".equals(x.transfer)||"arib-std-b67".equals(x.transfer)))throw new IllegalArgumentException("HDR preservation is not verified; use strict copy or an HDR-capable workflow");
  }
  if(cap>0&&Math.max(p.width,p.height)>cap){double s=(double)cap/Math.max(p.width,p.height);p.width=(int)(p.width*s);p.height=(int)(p.height*s);}
  if(loss){if(!r.pix.matches("yuv(420|422|444)p(10le|12le)?"))throw new IllegalArgumentException("Unsupported FFV1 pixel format");if(p.audio&&(r.channels<1||r.channels>2||r.audioRate<=0))throw new IllegalArgumentException("Lossless supports mono/stereo audio");}
  if(clone&&((p.width&1)!=0||(p.height&1)!=0))throw new IllegalArgumentException("Odd source dimensions cannot be cloned with the selected 4:2:0 path");
  if(!loss){p.width=Math.max(2,p.width/2*2);p.height=Math.max(2,p.height/2*2);}else{p.width=(p.width+1)/2*2;p.height=(p.height+1)/2*2;}
  if(clone&&!r.codec.matches("h264|hevc"))throw new IllegalArgumentException("Clone encoding supports H.264 and HEVC only");
  p.codec=loss?"ffv1":((mode==5||mode==7||clone&&r.codec.equals("hevc"))?"hevc":"h264");
  p.pix=loss?r.pix:clone&&r.pix.equals("yuv420p10le")?r.pix:"yuv420p";
  if(clone&&!r.pix.equals(p.pix))throw new IllegalArgumentException("Source pixel format cannot be cloned safely");
  if(clone&&!r.sar.equals("1:1"))throw new IllegalArgumentException("Non-square source pixels are not supported in clone encoding");
  p.fps=clone?r.fps:maxFps; if(!loss&&(!Double.isFinite(rate(p.fps))||rate(p.fps)<=0||rate(p.fps)>240))throw new IllegalArgumentException("Unsupported frame rate");
  p.crf=override!=null?override:mode==3&&r.crf!=null?r.crf:18;p.bitrate=r.bitrate;
  if(mode==2&&p.bitrate<=0)throw new IllegalArgumentException("Source video bitrate unavailable; choose Clone CRF instead");
  if(mode==3&&override==null&&r.crf==null)throw new IllegalArgumentException("Original CRF unavailable; enter an explicit CRF (18 suggested, not recovered)");
  p.audioRate=clone||loss?r.audioRate:48000;p.channels=clone||loss?r.channels:2;p.audioBitrate=clone&&r.audioBitrate>0?r.audioBitrate:192000;
  if(p.audio){if(p.audioRate<=0)p.audioRate=48000;if(p.channels<=0)p.channels=2;}
  if(clone||loss){p.transfer=r.transfer;p.colorSpace=r.colorSpace;p.primaries=r.primaries;p.range=r.range;}
  return p;
 }
 static int depth(String pix){return pix.contains("12")?12:pix.contains("10")?10:8;}
 static double reliableRate(Video v){double f=rate(v.fps);if(!Double.isFinite(f)||f<=0||f>240)return 0;double round=Math.rint(f);return Math.abs(f-round)<.25?round:f;}
 static int compare(Video a,int ar,Video b,int br){
  int c=Long.compare((long)a.orientedWidth(ar)*a.orientedHeight(ar),(long)b.orientedWidth(br)*b.orientedHeight(br));if(c!=0)return c;
  c=Integer.compare(depth(a.pix),depth(b.pix));if(c!=0)return c;
  c=Double.compare(reliableRate(a),reliableRate(b));if(c!=0)return c;
  if(a.codec.equals(b.codec))return Long.compare(a.bitrate,b.bitrate);
  return Integer.compare(a.codec.equals("hevc")?2:a.codec.equals("h264")?1:0,b.codec.equals("hevc")?2:b.codec.equals("h264")?1:0);
 }
 static Plan highest(List<Video> v,List<Integer> rot,int cap,Integer override,boolean cpu){
  int ref=0;for(int i=0;i<v.size();i++){Video x=v.get(i);if(x.width<2||x.height<2||!Double.isFinite(x.duration)||x.duration<=0)throw new IllegalArgumentException("Invalid clip metadata");if(compare(x,rot.get(i),v.get(ref),rot.get(ref))>0)ref=i;}
  Video r=v.get(ref);Plan p=new Plan();p.mode=AUTO;p.reference=ref;p.width=r.orientedWidth(rot.get(ref));p.height=r.orientedHeight(rot.get(ref));
  if(cap>0&&Math.max(p.width,p.height)>cap){double scale=(double)cap/Math.max(p.width,p.height);p.width=(int)(p.width*scale);p.height=(int)(p.height*scale);}
  p.width=Math.max(2,p.width/2*2);p.height=Math.max(2,p.height/2*2);
  int maxDepth=8;for(Video x:v)maxDepth=Math.max(maxDepth,depth(x.pix));
  if(maxDepth>10)throw new IllegalArgumentException("12-bit automatic encoding is not supported; try strict copy");
  p.codec=r.codec.equals("h264")&&maxDepth==8?"h264":"hevc";p.pix=maxDepth==10?"yuv420p10le":"yuv420p";
  p.fps=r.fps;p.crf=override==null?18:override;p.transfer=r.transfer;p.colorSpace=r.colorSpace;p.primaries=r.primaries;p.range=r.range;
  double fastest=0;for(int i=0;i<v.size();i++){
   Video x=v.get(i);
   if("smpte2084".equals(x.transfer)||"arib-std-b67".equals(x.transfer))throw new IllegalArgumentException("HDR encoding is not verified; try strict copy");
   if(!x.pix.matches("yuv420p(10le)?|yuvj420p")||!x.sar.equals("1:1")||!x.fieldOrder.equals("progressive"))throw new IllegalArgumentException("Auto encoding requires supported progressive square-pixel 4:2:0 sources");
   if(!Objects.equals(x.transfer,r.transfer)||!Objects.equals(x.colorSpace,r.colorSpace)||!Objects.equals(x.primaries,r.primaries)||!Objects.equals(x.range,r.range))throw new IllegalArgumentException("Mixed color metadata needs explicit color conversion");
   if(x.codec.equals(p.codec)&&x.pix.equals(r.pix)&&x.orientedWidth(rot.get(i))==r.orientedWidth(rot.get(ref))&&x.orientedHeight(rot.get(i))==r.orientedHeight(rot.get(ref)))p.bitrate=Math.max(p.bitrate,x.bitrate);
   double fps=reliableRate(x);if(fps>fastest){fastest=fps;p.fps=x.fps;}
   if(x.channels>0){p.audio=true;p.channels=Math.max(p.channels,x.channels);p.audioRate=Math.max(p.audioRate,x.audioRate);p.audioBitrate=Math.max(p.audioBitrate,x.audioBitrate);}
  }
  if(p.audio){if(p.channels>2)throw new IllegalArgumentException("Auto audio conversion currently supports mono/stereo");if(p.audioRate<=0)p.audioRate=48000;if(p.audioBitrate<=0)p.audioBitrate=192000;}
  p.hardware=!cpu&&p.pix.equals("yuv420p")&&p.bitrate>0;
  return p;
 }
 static String summary(Plan p,List<Video> videos){
  double seconds=0;for(Video v:videos)seconds+=v.duration;
  String size=p.bitrate>0?String.format(Locale.US,"~%.1f MiB",(p.bitrate+(p.audio?p.audioBitrate:0))*seconds/8/1048576):"size unknown (CRF)";
  return String.format(Locale.US,"Reference clip %d · %s %d×%d · VFR, ~%.2f nominal FPS · %d-bit · %s · %s · %s",p.reference+1,p.codec.toUpperCase(Locale.ROOT),p.width,p.height,rate(p.fps),depth(p.pix),p.bitrate>0?String.format(Locale.US,"%.2f Mb/s target",p.bitrate/1e6):"CRF "+p.crf,p.audio?String.format(Locale.US,"AAC %.0f kb/s, %d Hz, %d ch",p.audioBitrate/1000.0,p.audioRate,p.channels):"no audio",size);
 }
 static double rate(String s){try{String[] a=s.split("/");return a.length==2?Double.parseDouble(a[0])/Double.parseDouble(a[1]):Double.parseDouble(s);}catch(Exception e){return 0;}}
 static String transform(int rotation){switch(Math.floorMod(rotation,360)){case 90:return "transpose=clock,";case 180:return "hflip,vflip,";case 270:return "transpose=cclock,";case 0:return "";default:throw new IllegalArgumentException("Unsupported rotation");}}
 public static String filter(Plan p,int manual){String f=transform(manual);if(p.mode!=8)f+="scale="+p.width+":"+p.height+":force_original_aspect_ratio=decrease:force_divisible_by=2,";f+="pad="+p.width+":"+p.height+":(ow-iw)/2:(oh-ih)/2,setsar=1,format="+p.pix;if(p.mode!=8&&p.mode!=AUTO)f+=",fps="+p.fps;return f;}
 static void add(List<String>a,String...s){Collections.addAll(a,s);}
 public static String[] encode(String input,String out,Video v,Plan p,int manual,boolean fallback){
  List<String>a=new ArrayList<>();add(a,"-hide_banner","-y","-xerror","-threads","2","-i",input);if(p.audio&&v.channels==0)add(a,"-f","lavfi","-i","anullsrc=r="+p.audioRate+":cl="+(p.channels==1?"mono":"stereo"));add(a,"-map","0:v:0");if(p.audio)add(a,"-map",v.channels>0?"0:a:0":"1:a:0");else add(a,"-an");add(a,"-filter_threads","2","-vf",filter(p,manual),"-map_metadata","-1","-metadata:s:v:0","rotate=0");
  if(p.mode==8)add(a,"-c:v","ffv1","-level","3","-g","1","-fps_mode","passthrough");else{
   boolean hw=(p.mode==6||p.mode==7||p.mode==AUTO&&p.hardware)&&!fallback;add(a,"-c:v",hw?p.codec+"_mediacodec":p.codec.equals("hevc")?"libx265":"libx264");
   if(hw)add(a,"-b:v",Long.toString(p.bitrate>0?p.bitrate:8000000));else{add(a,"-preset","fast");if(p.mode==2||p.mode==AUTO&&p.bitrate>0)add(a,"-b:v",Long.toString(p.bitrate));else add(a,"-crf",Integer.toString(p.crf));if(p.codec.equals("hevc"))add(a,"-x265-params","pools=2:frame-threads=2");}
   add(a,"-pix_fmt",p.pix,"-threads","2");if(p.mode==AUTO)add(a,"-fps_mode","passthrough");
  }
  String[] keys={"-color_trc","-colorspace","-color_primaries","-color_range"};String[] values={p.transfer,p.colorSpace,p.primaries,p.range};for(int i=0;i<keys.length;i++)if(values[i]!=null&&!values[i].isEmpty()&&!values[i].equals("unknown")&&!values[i].equals("unspecified"))add(a,keys[i],values[i]);
  if(p.audio){if(p.mode==8)add(a,"-c:a","pcm_f32le");else add(a,"-c:a","pcm_f32le","-ar",Integer.toString(p.audioRate),"-ac",Integer.toString(p.channels),"-af",p.mode==AUTO?"aresample=async=1:first_pts=0,apad":"apad","-shortest");}
  add(a,out);return a.toArray(new String[0]);
 }
}
