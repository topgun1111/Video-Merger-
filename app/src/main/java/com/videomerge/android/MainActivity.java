package com.videomerge.android;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
 private static final int BG=0xffedf2f8, SURFACE=0xffffffff, INK=0xff142238, MUTED=0xff52647a,
  BLUE=0xff075acb, SOFT=0xffe5efff, LINE=0xffccd8e6, PREVIEW=0xff101c2c;
 private static final int PICK=41;
 private final int[] caps={0,3840,1920,1280,720};
 private final ArrayList<JSONObject> clips=new ArrayList<>();
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final ExecutorService previews=Executors.newFixedThreadPool(2);
 private final ArrayList<Future<?>> previewTasks=new ArrayList<>();
 private final LruCache<String,PreviewData> previewCache=new LruCache<String,PreviewData>(24*1024*1024){
  @Override protected int sizeOf(String key,PreviewData value){return value.bitmap==null?1024:value.bitmap.getAllocationByteCount()+1024;}
 };
 private LinearLayout root,list,controls;
 private TextView status,pending,clipCount,progressText;
 private ProgressBar progress;
 private Spinner mode,reference,cap;
 private EditText name,crf;
 private Button add,start,resume,discard,pause,open,analyze; private boolean analyzing=false;
 private int columns=1,renderGeneration=0;
 private static final class PreviewData {
  final Bitmap bitmap;final String dimensions,bitrate,duration;
  PreviewData(Bitmap bitmap,String dimensions,String bitrate,String duration){
   this.bitmap=bitmap;this.dimensions=dimensions;this.bitrate=bitrate;this.duration=duration;
  }
 }
 private final Runnable refresh=new Runnable(){
  @Override public void run(){
   boolean active=MergeService.running,has=MergeService.manifest(MainActivity.this).exists();
   int percent=Math.max(0,Math.min(100,MergeService.progress));
   status.setText(MergeService.message);progress.setProgress(percent);
   progressText.setText(percent+"%");
   pending.setText(active?"Processing your videos":has?"Saved job available · resume reuses completed clips.":"No unfinished job");
   start.setEnabled(!active&&!has&&!analyzing&&!clips.isEmpty());analyze.setEnabled(!active&&!has&&!analyzing&&!clips.isEmpty());
   resume.setEnabled(!active&&has);discard.setEnabled(!active&&has);
   pause.setEnabled(active);open.setEnabled(MergeService.result!=null);
   handler.postDelayed(this,500);
  }
 };
 int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+.5f);}
 GradientDrawable shape(int fill,int radius,int stroke){
  GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));
  if(stroke!=0)d.setStroke(dp(1),stroke);return d;
 }
 ColorStateList colors(int enabled,int disabled){
  return new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{disabled,enabled});
 }
 Drawable actionBackground(boolean primary){
  StateListDrawable states=new StateListDrawable();
  states.addState(new int[]{-android.R.attr.state_enabled},shape(0xfff1f3f6,12,0xffe2e7ee));
  states.addState(new int[]{},shape(primary?BLUE:SOFT,12,primary?0:LINE));
  return new RippleDrawable(ColorStateList.valueOf(primary?0x33ffffff:0x22075acb),states,shape(Color.WHITE,12,0));
 }
 TextView label(String text,int size){
  TextView t=new TextView(this);t.setText(text);t.setTextColor(INK);t.setTextSize(size);
  t.setPadding(0,dp(3),0,dp(3));return t;
 }
 TextView muted(String text,int size){TextView t=label(text,size);t.setTextColor(MUTED);return t;}
 TextView bold(String text,int size){TextView t=label(text,size);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
 Button button(String t,Runnable r){return styledButton(t,false,r);}
 Button styledButton(String t,boolean primary,Runnable r){
  Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setTextSize(14);
  b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  b.setTextColor(colors(primary?Color.WHITE:BLUE,0xff8793a4));
  b.setBackgroundTintList(null);b.setBackground(actionBackground(primary));
  b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setPadding(dp(10),dp(8),dp(10),dp(8));
  b.setStateListAnimator(null);b.setOnClickListener(v->r.run());return b;
 }
 LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
 LinearLayout horizontal(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
 void weight(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
 void space(LinearLayout p,int n){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
 void gap(LinearLayout p,int n){p.addView(new View(this),new LinearLayout.LayoutParams(dp(n),1));}
 void card(LinearLayout v){
  v.setBackground(shape(SURFACE,20,LINE));v.setPadding(dp(14),dp(14),dp(14),dp(14));
  v.setElevation(dp(1));
 }
 void section(LinearLayout parent,String number,String title,String subtitle){
  LinearLayout row=horizontal();TextView badge=bold(number,17);badge.setTextColor(BLUE);
  badge.setGravity(Gravity.CENTER);badge.setBackground(shape(SOFT,20,0));
  row.addView(badge,new LinearLayout.LayoutParams(dp(36),dp(36)));gap(row,10);
  LinearLayout words=vertical();words.addView(bold(title,20));words.addView(muted(subtitle,13));
  weight(row,words);parent.addView(row);space(parent,12);
 }
 Spinner spinner(String[] values){
  Spinner s=new Spinner(this,Spinner.MODE_DROPDOWN);setOptions(s,values);
  s.setMinimumHeight(dp(48));s.setPadding(dp(12),dp(4),dp(12),dp(4));
  s.setBackgroundTintList(colors(BLUE,0xffa8b3c1));return s;
 }
 void setOptions(Spinner s,String[] values){
  ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,values){
   @Override public View getView(int position,View convertView,android.view.ViewGroup parent){
    TextView v=(TextView)super.getView(position,convertView,parent);v.setTextColor(INK);v.setTextSize(15);
    v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);v.setGravity(Gravity.CENTER_VERTICAL);
    v.setMinHeight(dp(44));return v;
   }
   @Override public View getDropDownView(int position,View convertView,android.view.ViewGroup parent){
    TextView v=(TextView)super.getDropDownView(position,convertView,parent);v.setTextColor(INK);v.setTextSize(15);
    v.setMinHeight(dp(48));v.setPadding(dp(16),dp(8),dp(12),dp(8));return v;
   }
  };
  adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(adapter);
 }
 void field(LinearLayout parent,String title,View input){parent.addView(muted(title,13));parent.addView(input);space(parent,8);}
 EditText edit(String hint){
  EditText e=new EditText(this);e.setHint(hint);e.setSingleLine();e.setTextSize(15);e.setTextColor(INK);
  e.setHintTextColor(MUTED);e.setMinHeight(dp(48));e.setPadding(dp(12),dp(9),dp(12),dp(9));
  StateListDrawable background=new StateListDrawable();
  background.addState(new int[]{-android.R.attr.state_enabled},shape(0xfff1f3f6,12,LINE));
  background.addState(new int[]{android.R.attr.state_focused},shape(SURFACE,12,BLUE));
  background.addState(new int[]{},shape(SURFACE,12,LINE));e.setBackgroundTintList(null);e.setBackground(background);return e;
 }
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
   requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},9);
  if(b!=null)try{JSONArray a=new JSONArray(b.getString("clips","[]"));for(int i=0;i<a.length();i++)clips.add(a.getJSONObject(i));}catch(Exception ignored){}
  LinearLayout screen=vertical();screen.setBackgroundColor(BG);
  if(Build.VERSION.SDK_INT>=35){
   screen.setOnApplyWindowInsetsListener((v,in)->{
    Insets s=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
    v.setPadding(s.left,s.top,s.right,s.bottom);return in;
   });
  }
  LinearLayout bar=horizontal();bar.setBackgroundColor(0xffe5efff);bar.setPadding(dp(16),dp(12),dp(16),dp(12));
  TextView logo=bold("▶",22);logo.setTextColor(Color.WHITE);logo.setGravity(Gravity.CENTER);
  logo.setBackground(shape(BLUE,13,0));bar.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));gap(bar,12);
  LinearLayout brand=vertical();TextView title=bold("VideoMerge",23);title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);
  brand.addView(title);brand.addView(muted("Offline video studio",12));weight(bar,brand);
  Button updates=button("Updates",()->new AppUpdater(this).settings());updates.setContentDescription("App updates, "+BuildConfig.VERSION_NAME);bar.addView(updates);
  screen.addView(bar);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
  root=vertical();root.setPadding(dp(12),dp(12),dp(12),dp(20));scroll.addView(root);
  screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(screen);
  if(Build.VERSION.SDK_INT>=35)screen.requestApplyInsets();

  LinearLayout sources=vertical();card(sources);root.addView(sources);
  section(sources,"1","Videos to merge","Choose clips and arrange the merge sequence.");
  LinearLayout sourceActions=horizontal();clipCount=muted("0 clips",14);weight(sourceActions,clipCount);
  add=styledButton("+ Add videos",true,this::pick);sourceActions.addView(add);sources.addView(sourceActions);space(sources,12);
  list=vertical();sources.addView(list,new LinearLayout.LayoutParams(-1,-2));
  columns=getResources().getConfiguration().screenWidthDp>=560?2:1;
  list.addOnLayoutChangeListener((v,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->{
   int width=right-left;if(width<=0)return;int next=width>=dp(500)?2:1;
   if(next!=columns){columns=next;list.post(()->{if(!isDestroyed())render();});}
  });
  space(root,14);

  controls=vertical();card(controls);root.addView(controls);
  section(controls,"2","Quality and output","Choose the merge mode and output settings.");
  mode=spinner(Quality.MODES);mode.setSelection(Quality.AUTO);field(controls,"Merge mode",mode);
  TextView info=muted("",14);info.setBackground(shape(SOFT,12,0));info.setPadding(dp(12),dp(10),dp(12),dp(10));controls.addView(info);space(controls,12);
  reference=spinner(new String[]{"First clip"});field(controls,"Reference clip for Clone mode",reference);
  cap=spinner(new String[]{"Original size","4K maximum edge","1920 maximum edge","1280 maximum edge","720 maximum edge"});field(controls,"Resolution limit",cap);
  crf=edit("18 suggested · leave empty for auto");crf.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);field(controls,"Optional CRF 1–51 (CPU only)",crf);
  name=edit("Output file name");name.setText("merged");field(controls,"Output file name",name);
  analyze=button("Analyze automatic output quality",this::analyzeQuality);controls.addView(analyze);space(controls,8);
  controls.addView(muted("Saved to Movies/VideoMerge. Original files remain unchanged.",13));
  mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   @Override public void onNothingSelected(AdapterView<?> p){}
   @Override public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
    String[] descriptions={
     "No re-encoding. Incompatible streams or unsafe packet timing are rejected.",
     "Try verified copying; otherwise CPU H.264 encoding. May reduce quality.",
     "Try verified copying first; otherwise match reference dimensions, codec, frame rate and target video bitrate. Bitrate is not an exact quality guarantee.",
     "Try verified copying first; otherwise use explicit original CRF metadata or your manual value. 18 is a suggested value, not a recovered setting.",
     "CPU H.264, adjustable CRF.","CPU HEVC, adjustable CRF.",
     "Android MediaCodec H.264; device-dependent. No silent CPU fallback.",
     "Android MediaCodec HEVC; device-dependent. No silent CPU fallback.",
     "FFV1 + float PCM in MKV, no scaling, transformed frame hash verification. Very large files; supported SDR inputs only.",
     "Default: try strict and smart lossless copying first; otherwise select the highest measurable source quality, preserve VFR and attempt hardware encoding with CPU fallback.",
     "Preserve compressed video packets, normalize compatible timing, and repair audio if needed. Reject if video cannot be verified; never re-encode video."};
    if(pos<0||pos>=descriptions.length)return;
    info.setText(descriptions[pos]);crf.setEnabled(pos==1||pos==3||pos==4||pos==5||pos==Quality.AUTO);
    reference.setEnabled(pos==2||pos==3);cap.setEnabled(pos!=0&&pos!=2&&pos!=3&&pos!=8&&pos!=Quality.SMART_LOSSLESS);
    if(!cap.isEnabled())cap.setSelection(0);
   }
  });
  space(root,14);

  LinearLayout jobs=vertical();card(jobs);root.addView(jobs);
  section(jobs,"3","Merge and recovery","Monitor progress and manage saved jobs.");
  LinearLayout panel=vertical();panel.setBackground(shape(SOFT,14,0));panel.setPadding(dp(12),dp(10),dp(12),dp(10));
  LinearLayout statusRow=horizontal();status=bold("Ready",17);weight(statusRow,status);
  progressText=bold("0%",14);progressText.setTextColor(BLUE);statusRow.addView(progressText);panel.addView(statusRow);
  pending=muted("",13);panel.addView(pending);
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);
  progress.setProgressTintList(ColorStateList.valueOf(BLUE));panel.addView(progress,new LinearLayout.LayoutParams(-1,dp(12)));
  jobs.addView(panel);space(jobs,12);
  LinearLayout row=horizontal();pause=button("Ⅱ  Pause",MergeService::pause);resume=button("▶  Resume",this::resumeSaved);
  weight(row,pause);gap(row,8);weight(row,resume);jobs.addView(row);space(jobs,8);
  row=horizontal();discard=button("Discard saved job",()->new AlertDialog.Builder(this)
    .setMessage("Remove saved temporary files? Source videos are not deleted.").setNegativeButton("Keep",null)
    .setPositiveButton("Discard",(d,w)->{if(!MergeService.running)MergeService.delete(MergeService.work(this));}).show());
  open=button("Open output",()->{if(MergeService.result!=null)view(MergeService.result);});
  weight(row,discard);gap(row,8);weight(row,open);jobs.addView(row);space(jobs,14);
  start=styledButton("Merge videos",true,this::start);start.setTextSize(17);start.setMinHeight(dp(56));jobs.addView(start,new LinearLayout.LayoutParams(-1,dp(56)));
  render();
  if(b!=null){mode.setSelection(b.getInt("mode",Quality.AUTO));reference.setSelection(Math.min(b.getInt("reference",0),Math.max(0,clips.size()-1)));
   cap.setSelection(b.getInt("cap",0));crf.setText(b.getString("crf",""));name.setText(b.getString("name","merged"));}
  handler.post(refresh);
 }
 @Override protected void onSaveInstanceState(Bundle b){
  super.onSaveInstanceState(b);b.putString("clips",new JSONArray(clips).toString());
  b.putInt("mode",mode.getSelectedItemPosition());b.putInt("reference",reference.getSelectedItemPosition());
  b.putInt("cap",cap.getSelectedItemPosition());b.putString("crf",crf.getText().toString());b.putString("name",name.getText().toString());
 }
 @Override protected void onDestroy(){
  handler.removeCallbacks(refresh);for(Future<?> task:previewTasks)task.cancel(true);
  previews.shutdownNow();previewCache.evictAll();super.onDestroy();
 }
 void pick(){
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);
  i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,PICK);
 }
 @Override protected void onActivityResult(int r,int c,Intent data){
  super.onActivityResult(r,c,data);if(r!=PICK||c!=RESULT_OK||data==null)return;
  ArrayList<Uri> uris=new ArrayList<>();
  if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());
  else if(data.getData()!=null)uris.add(data.getData());
  for(Uri u:uris)try{
   getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);
   JSONObject o=new JSONObject();o.put("uri",u.toString());o.put("rotation",0);String n="Video "+(clips.size()+1);
   try(android.database.Cursor cursor=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
    if(cursor!=null&&cursor.moveToFirst()&&cursor.getString(0)!=null)n=cursor.getString(0);
   }
   o.put("name",n);clips.add(o);
  }catch(Exception e){alert("Cannot retain access to this video: "+e.getMessage());}
  render();
 }
 void view(Uri u){
  try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(u,"video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}
  catch(Exception e){alert("No compatible video player installed.");}
 }
 // The measured width, not the source video dimensions, determines every preview height.
 private final class PreviewFrame extends FrameLayout {
  PreviewFrame(){super(MainActivity.this);setBackground(shape(PREVIEW,12,0));setClipToOutline(true);}
  @Override protected void onMeasure(int widthSpec,int heightSpec){
   int w=MeasureSpec.getSize(widthSpec);
   super.onMeasure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.max(1,Math.round(w*9f/16f)),MeasureSpec.EXACTLY));
  }
 }
 private TextView overlay(String value,int textSize){
  TextView v=bold(value,textSize);v.setTextColor(Color.WHITE);v.setGravity(Gravity.CENTER);v.setPadding(dp(7),dp(3),dp(7),dp(3));
  v.setBackground(shape(0xbb101c2c,8,0));return v;
 }
 private static String duration(String raw){
  try{long sec=Math.max(0,Long.parseLong(raw)/1000);
   return sec>=3600?String.format(Locale.US,"%d:%02d:%02d",sec/3600,(sec/60)%60,sec%60):String.format(Locale.US,"%02d:%02d",sec/60,sec%60);
  }catch(Exception e){return "—";}
 }
 private PreviewData readPreview(Uri uri,int rotation)throws Exception{
  try(MediaMetadataRetriever m=new MediaMetadataRetriever()){
   m.setDataSource(this,uri);
   String w=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH),h=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
   String bit=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE),dur=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
   String rate="Bitrate unknown";try{rate=String.format(Locale.US,"%.2f Mb/s overall",Double.parseDouble(bit)/1e6);}catch(Exception ignored){}
   Bitmap frame=m.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,960,540);
   if(frame==null)frame=m.getScaledFrameAtTime(-1,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,960,540);
   if(frame!=null&&rotation!=0){Matrix matrix=new Matrix();matrix.postRotate(rotation);Bitmap rotated=Bitmap.createBitmap(frame,0,0,frame.getWidth(),frame.getHeight(),matrix,true);if(rotated!=frame)frame.recycle();frame=rotated;}
   return new PreviewData(frame,w!=null&&h!=null?w+" × "+h:"Resolution unknown",rate,duration(dur));
  }
 }
 private void showPreview(PreviewData data,ImageView thumb,TextView meta,TextView durationBadge,TextView fallback,int rot){
  thumb.setImageBitmap(data.bitmap);durationBadge.setText(data.duration);
  meta.setText(data.dimensions+" · "+data.bitrate+"\nRotation: "+rot+"°");
  fallback.setVisibility(data.bitmap==null?View.VISIBLE:View.GONE);
 }
 private void mutate(JSONObject selected,Runnable edit){
  edit.run();render();
  int i=selected==null?-1:clips.indexOf(selected);if(i>=0)reference.setSelection(i);
 }
 private JSONObject referenceClip(){
  int i=reference.getSelectedItemPosition();return i>=0&&i<clips.size()?clips.get(i):null;
 }
 private LinearLayout clipCard(int idx,int generation){
  JSONObject c=clips.get(idx);Uri uri=Uri.parse(c.optString("uri"));int rot=c.optInt("rotation");String filename=c.optString("name","Video");
  LinearLayout item=vertical();item.setBackground(shape(SURFACE,16,LINE));item.setPadding(dp(7),dp(7),dp(7),dp(7));item.setElevation(dp(2));
  PreviewFrame frame=new PreviewFrame();item.addView(frame,new LinearLayout.LayoutParams(-1,-2));
  ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
  frame.addView(thumb,new FrameLayout.LayoutParams(-1,-1));
  TextView fallback=overlay("Preview unavailable",12);FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);fp.setMargins(dp(8),0,0,dp(8));frame.addView(fallback,fp);fallback.setVisibility(View.GONE);
  TextView order=overlay(String.valueOf(idx+1),14);FrameLayout.LayoutParams op=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);op.setMargins(dp(8),dp(8),0,0);frame.addView(order,op);
  TextView durationBadge=overlay("—",13);FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);bp.setMargins(0,0,dp(8),dp(8));frame.addView(durationBadge,bp);
  TextView play=overlay("▶",21);play.setBackground(shape(0xbb101c2c,30,0xffffffff));frame.addView(play,new FrameLayout.LayoutParams(dp(52),dp(52),Gravity.CENTER));
  frame.setOnClickListener(v->view(uri));frame.setContentDescription("Play preview of "+filename);frame.setFocusable(true);
  space(item,5);
  LinearLayout details=horizontal();LinearLayout words=vertical();
  TextView title=bold(filename,15);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);words.addView(title);
  TextView meta=muted("Inspecting video…\nRotation: "+rot+"°",12);meta.setLines(2);meta.setEllipsize(TextUtils.TruncateAt.END);words.addView(meta);weight(details,words);
  Button more=button("⋮",()->{});more.setTextSize(22);more.setContentDescription("Options for "+filename);
  more.setOnClickListener(v->{
   PopupMenu menu=new PopupMenu(this,more);
   menu.getMenu().add(0,1,0,"Play video");menu.getMenu().add(0,2,1,"Rotate 90°");
   menu.getMenu().add(0,3,2,"Move up").setEnabled(idx>0);
   menu.getMenu().add(0,4,3,"Move down").setEnabled(idx<clips.size()-1);
   menu.getMenu().add(0,5,4,"Remove clip");
   menu.setOnMenuItemClickListener(m->{
    if(idx>=clips.size()||clips.get(idx)!=c)return false;
    JSONObject selected=referenceClip();
    switch(m.getItemId()){
     case 1:view(uri);return true;
     case 2:mutate(selected,()->{try{c.put("rotation",(c.optInt("rotation")+90)%360);}catch(Exception ignored){}});return true;
     case 3:if(idx>0)mutate(selected,()->Collections.swap(clips,idx,idx-1));return true;
     case 4:if(idx<clips.size()-1)mutate(selected,()->Collections.swap(clips,idx,idx+1));return true;
     case 5:mutate(selected,()->clips.remove(idx));return true;
     default:return false;
    }
   });menu.show();
  });details.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));item.addView(details);
  LinearLayout arrows=horizontal();
  Button up=button("↑ Move up",()->{if(idx>0)mutate(referenceClip(),()->Collections.swap(clips,idx,idx-1));});
  Button down=button("↓ Move down",()->{if(idx<clips.size()-1)mutate(referenceClip(),()->Collections.swap(clips,idx,idx+1));});
  up.setEnabled(idx>0);down.setEnabled(idx<clips.size()-1);
  up.setTextSize(12);down.setTextSize(12);up.setPadding(dp(4),dp(5),dp(4),dp(5));down.setPadding(dp(4),dp(5),dp(4),dp(5));
  weight(arrows,up);gap(arrows,6);weight(arrows,down);item.addView(arrows);
  String key=uri.toString()+"#"+rot;
  PreviewData cached=previewCache.get(key);
  if(cached!=null)showPreview(cached,thumb,meta,durationBadge,fallback,rot);
  else previewTasks.add(previews.submit(()->{
   try{
    PreviewData data=readPreview(uri,rot);
    if(Thread.currentThread().isInterrupted())return;
    previewCache.put(key,data);
    runOnUiThread(()->{if(!isDestroyed()&&generation==renderGeneration)showPreview(data,thumb,meta,durationBadge,fallback,rot);});
   }catch(Exception e){
    runOnUiThread(()->{if(!isDestroyed()&&generation==renderGeneration){meta.setText("Preview unavailable\nRotation: "+rot+"°");fallback.setVisibility(View.VISIBLE);}});
   }
  }));
  return item;
 }
 void render(){
  int prev=reference.getSelectedItemPosition();int generation=++renderGeneration;
  for(Future<?> task:previewTasks)task.cancel(true);previewTasks.clear();
  if(previews instanceof ThreadPoolExecutor)((ThreadPoolExecutor)previews).purge();
  list.removeAllViews();clipCount.setText(clips.size()==1?"1 clip":clips.size()+" clips");
  String[] refs=new String[Math.max(1,clips.size())];
  if(clips.isEmpty()){
   refs[0]="First clip";TextView empty=muted("No videos selected\nTap Add videos to choose your clips.",15);
   empty.setGravity(Gravity.CENTER);empty.setBackground(shape(BG,14,LINE));empty.setPadding(dp(12),dp(30),dp(12),dp(30));list.addView(empty);
  }
  for(int i=0;i<clips.size();i++)refs[i]=(i+1)+". "+clips.get(i).optString("name");
  for(int first=0;first<clips.size();first+=columns){
   LinearLayout row=horizontal();row.setGravity(Gravity.TOP);
   for(int col=0;col<columns;col++){
    if(col>0)gap(row,10);
    int idx=first+col;
    if(idx<clips.size())weight(row,clipCard(idx,generation));else weight(row,new View(this));
   }
   list.addView(row,new LinearLayout.LayoutParams(-1,-2));if(first+columns<clips.size())space(list,10);
  }
  setOptions(reference,refs);reference.setSelection(Math.max(0,Math.min(prev,refs.length-1)));
 }
 void alert(String m){new AlertDialog.Builder(this).setMessage(m).setPositiveButton("OK",null).show();}
 void analyzeQuality(){inspectQuality(null,null);}
 void inspectQuality(JSONObject job,Runnable save){
  if(analyzing||MergeService.running||clips.isEmpty()||MergeService.manifest(this).exists())return;
  analyzing=true;analyze.setEnabled(false);start.setEnabled(false);
  ArrayList<JSONObject> snapshot=new ArrayList<>();try{if(job!=null){JSONArray sources=job.getJSONArray("clips");for(int i=0;i<sources.length();i++)snapshot.add(sources.getJSONObject(i));}else for(JSONObject c:clips)snapshot.add(new JSONObject(c.toString()));}catch(Exception e){analyzing=false;alert(e.getMessage());return;}
  int limit=caps[cap.getSelectedItemPosition()];String value=crf.getText().toString().trim();Integer override=null;try{if(!value.isEmpty()&&crf.isEnabled())override=Integer.valueOf(value);}catch(Exception e){analyzing=false;alert("Invalid CRF");return;}final Integer selectedCrf=override;
  analyze.setText("Analyzing clips…");
  previews.submit(()->{try{
   ArrayList<Quality.Video> videos=new ArrayList<>();ArrayList<Integer> rotations=new ArrayList<>();
   for(JSONObject c:snapshot){String path=com.arthenica.ffmpegkit.FFmpegKitConfig.getSafParameterForRead(this,Uri.parse(c.getString("uri")));videos.add(MergeService.video(MergeService.probe(path)));rotations.add(c.getInt("rotation"));}
   Quality.Plan plan=Quality.plan(videos,rotations,Quality.AUTO,0,limit,selectedCrf,false);
   String detail=Quality.summary(plan,videos)+"\n\nReference: "+snapshot.get(plan.reference).optString("name")+"\n\nEncoding estimate only. Verified packet copy may produce a different size and does not change the original video bitrate. Hardware support is tested at runtime.";
   runOnUiThread(()->{if(!isDestroyed()){if(save==null)alert(detail);else new AlertDialog.Builder(this).setTitle("Automatic highest quality").setMessage(detail+"\n\nStrict and smart lossless copy are tried first. If video must be encoded, quality may change.").setNegativeButton("Cancel",null).setPositiveButton("Merge",(d,w)->save.run()).show();}});
  }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()){if(save==null)alert("Automatic quality analysis: "+e.getMessage());else new AlertDialog.Builder(this).setTitle("Encoding plan unavailable").setMessage("Automatic analysis could not verify an encoding plan: "+e.getMessage()+". You may still try packet-preserving merge; no output will be published if validation fails.").setNegativeButton("Cancel",null).setPositiveButton("Try merge",(d,w)->save.run()).show();}});}
  finally{runOnUiThread(()->{analyzing=false;if(!isDestroyed())analyze.setText("Analyze automatic output quality");});}});
 }
 void start(){if(clips.isEmpty()||MergeService.running||MergeService.manifest(this).exists())return;try{int pos=mode.getSelectedItemPosition();String value=crf.getText().toString().trim();Integer q=crf.isEnabled()&&!value.isEmpty()?Integer.valueOf(value):null;if(q!=null&&(q<1||q>51))throw new IllegalArgumentException("CRF must be 1–51");JSONObject j=new JSONObject();j.put("clips",new JSONArray(clips));j.put("mode",pos);j.put("reference",Math.max(0,reference.getSelectedItemPosition()));j.put("cap",caps[cap.getSelectedItemPosition()]);j.put("name",name.getText().toString());j.put("crf",q==null?JSONObject.NULL:q);Runnable save=()->{try{MergeService.write(MergeService.manifest(this),j.toString());launch();}catch(Exception e){alert(e.getMessage());}};if(pos==Quality.AUTO)inspectQuality(j,save);else if(pos==Quality.SMART_LOSSLESS)new AlertDialog.Builder(this).setTitle("Smart lossless").setMessage("Video packets remain unchanged if verified; audio may be re-encoded to repair timing. Continue?").setNegativeButton("Cancel",null).setPositiveButton("Merge",(d,w)->save.run()).show();else if(pos>=1&&pos<=7)new AlertDialog.Builder(this).setTitle("Encoding may reduce quality").setMessage("If direct copying is unavailable in Auto or Clone modes, video will be re-encoded. Explicit CPU/hardware modes always re-encode. Mixed clips may be resized and frame rates normalized. Continue?").setNegativeButton("Cancel",null).setPositiveButton("Merge",(d,w)->save.run()).show();else save.run();}catch(Exception e){alert(e.getMessage());}}
 // Strict-copy jobs have never created encoded segments. Offer an explicit
 // alternative without discarding imported originals or silently changing quality.
 void resumeSaved(){
  if(MergeService.running||!MergeService.manifest(this).exists())return;
  try{
   JSONObject job=MergeService.read(MergeService.manifest(this));
   if(job.getInt("mode")!=0||job.has("pendingUri")){launch();return;}
   new AlertDialog.Builder(this).setTitle("Resume strict-copy job")
    .setMessage("Strict copy does not change compressed video or audio, but rejects incompatible timing. You can retry strict copy, or try Clone source bitrate, which may re-encode using the saved first clip's codec, resolution and target bitrate. Re-encoding can reduce quality and normalize frame timing.")
    .setNegativeButton("Cancel",null).setNeutralButton("Retry strict",(d,w)->launch())
    .setPositiveButton("Clone bitrate",(d,w)->{
     if(MergeService.running)return;
     try{
      JSONObject saved=MergeService.read(MergeService.manifest(this));
      if(saved.getInt("mode")!=0||saved.has("pendingUri"))throw new IllegalStateException("Saved job changed; reopen Resume.");
      saved.put("mode",2);saved.put("reference",0);saved.put("cap",0);saved.put("crf",JSONObject.NULL);
      MergeService.write(MergeService.manifest(this),saved.toString());
      mode.setSelection(2);launch();
     }catch(Exception e){alert(e.getMessage());}
    }).show();
  }catch(Exception e){alert(e.getMessage());}
 }
 void launch(){if(MergeService.running||!MergeService.manifest(this).exists())return;try{startForegroundService(new Intent(this,MergeService.class));}catch(Exception e){alert(e.getMessage());}}
}
