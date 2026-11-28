package com.videomerge.android;
import java.util.*;
/** Pure command planner; no Android dependencies. */
public final class Quality {
 public static final String[] MODES={"Strict packet copy", "Smart / Auto", "Clone source bitrate", "Clone source CRF", "CPU H.264", "CPU HEVC", "Hardware H.264", "Hardware HEVC", "True lossless FFV1"};
 public static final class Video {
  public String codec="h264",pix="yuv420p",fps="30/1",audioCodec="",transfer="",colorSpace="",primaries="",range="",sar="1:1",fieldOrder="progressive";
  public int width,height,rotation,channels,audioRate; public long bitrate,audioBitrate; public double duration; public boolean extra; public Integer crf;
  public int orientedWidth(int manual){return Math.floorMod(rotation+manual,180)==90?height:width;}
  public int orientedHeight(int manual){return Math.floorMod(rotation+manual,180)==90?width:height;}
 }
 public static final class Plan {
  public int width,height,mode,crf; public long bitrate,audioBitrate; public int audioRate,channels; public boolean audio; public String codec,pix,fps,transfer,colorSpace,primaries,range;
 }
 public static Plan plan(List<Video> v,List<Integer> rotations,int mode,int ref,int cap,Integer override,boolean hardwareFallback){
  if(v.isEmpty()||v.size()!=rotations.size()||ref<0||ref>=v.size()||mode<0||mode>=MODES.length||cap<0)throw new IllegalArgumentException("Invalid selection");
  if(override!=null&&(override<1||override>51))throw new IllegalArgumentException("CRF must be 1–51");
  Plan p=new Plan();p.mode=mode;Video r=v.get(ref); boolean clone=mode==2||mode==3; boolean loss=mode==8;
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
 static double rate(String s){try{String[] a=s.split("/");return a.length==2?Double.parseDouble(a[0])/Double.parseDouble(a[1]):Double.parseDouble(s);}catch(Exception e){return 0;}}
 static String transform(int rotation){switch(Math.floorMod(rotation,360)){case 90:return "transpose=clock,";case 180:return "hflip,vflip,";case 270:return "transpose=cclock,";case 0:return "";default:throw new IllegalArgumentException("Unsupported rotation");}}
 public static String filter(Plan p,int manual){String f=transform(manual);if(p.mode!=8)f+="scale="+p.width+":"+p.height+":force_original_aspect_ratio=decrease:force_divisible_by=2,";f+="pad="+p.width+":"+p.height+":(ow-iw)/2:(oh-ih)/2,setsar=1,format="+p.pix;if(p.mode!=8)f+=",fps="+p.fps;return f;}
 static void add(List<String>a,String...s){Collections.addAll(a,s);}
 public static String[] encode(String input,String out,Video v,Plan p,int manual,boolean fallback){
  List<String>a=new ArrayList<>();add(a,"-hide_banner","-y","-xerror","-threads","2","-i",input);if(p.audio&&v.channels==0)add(a,"-f","lavfi","-i","anullsrc=r="+p.audioRate+":cl="+(p.channels==1?"mono":"stereo"));add(a,"-map","0:v:0");if(p.audio)add(a,"-map",v.channels>0?"0:a:0":"1:a:0");else add(a,"-an");add(a,"-filter_threads","2","-vf",filter(p,manual),"-map_metadata","-1","-metadata:s:v:0","rotate=0");
  if(p.mode==8)add(a,"-c:v","ffv1","-level","3","-g","1","-fps_mode","passthrough");else{
   boolean hw=(p.mode==6||p.mode==7)&&!fallback;add(a,"-c:v",hw?p.codec+"_mediacodec":p.codec.equals("hevc")?"libx265":"libx264");
   if(hw)add(a,"-b:v",Long.toString(p.bitrate>0?p.bitrate:8000000));else{add(a,"-preset","fast");if(p.mode==2)add(a,"-b:v",Long.toString(p.bitrate));else add(a,"-crf",Integer.toString(p.crf));if(p.codec.equals("hevc"))add(a,"-x265-params","pools=2:frame-threads=2");}
   add(a,"-pix_fmt",p.pix,"-threads","2");
  }
  String[] keys={"-color_trc","-colorspace","-color_primaries","-color_range"};String[] values={p.transfer,p.colorSpace,p.primaries,p.range};for(int i=0;i<keys.length;i++)if(values[i]!=null&&!values[i].isEmpty()&&!values[i].equals("unknown")&&!values[i].equals("unspecified"))add(a,keys[i],values[i]);
  if(p.audio){if(p.mode==8)add(a,"-c:a","pcm_f32le");else add(a,"-c:a","pcm_f32le","-ar",Integer.toString(p.audioRate),"-ac",Integer.toString(p.channels),"-af","apad","-shortest");}
  add(a,out);return a.toArray(new String[0]);
 }
}
