package com.ferhugar.mifotografia.premium;
import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Range;
import android.util.Rational;
import android.util.Size;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.*;


/** Camera2 capture screen. Only publicly exposed sensors/controls are used. */
public final class ProCameraActivity extends Activity {
 static final int REQUEST_CAMERA=41;
 static final int BG=0xff101216,PANEL=0xff20252c,INK=0xfff0f3f5,MUTED=0xffaeb7c2,GOLD=0xffdfc28b,LINE=0xff58616b;
 private TextureView texture;
 private TextView status,capabilities,chosen,filterText;
 private EditText iso,shutter,wb,ev;
 private Spinner lens;
 private Button capture;
 private final ArrayList<CameraInfo> cameras=new ArrayList<>();
 private CameraManager manager;
 private HandlerThread thread;private Handler handler;
 private CameraDevice device;private CameraCaptureSession session;private ImageReader reader;private Surface previewSurface;
 private volatile int generation,shotId;private volatile boolean resumed,ready,busy;
 private volatile Integer meterISO; private volatile Long meterTime;
 private volatile String lastApplied="";
 private volatile boolean jpegReceived, resultReceived;
 private CameraInfo selected;
 private Size previewSize;
 private JSONObject preset;
 private int chosenIndex;
 private boolean spinnerReady=false;
 static final class CameraInfo {
   String id,label;CameraCharacteristics info;double equivalent;
   CameraInfo(String id,CameraCharacteristics info,double equivalent,String label){this.id=id;this.info=info;this.equivalent=equivalent;this.label=label;}
   public String toString(){return label;}
 }
 @Override public void onCreate(Bundle b){
   super.onCreate(b);
   getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
   try{preset=new JSONObject(getIntent().getStringExtra("preset"));}catch(Exception e){preset=new JSONObject();}
   manager=(CameraManager)getSystemService(CAMERA_SERVICE);
   ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
   LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(15),dp(16),dp(20));scroll.addView(root);
   setContentView(scroll);
   LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
   Button back=button("‹ Volver",false);back.setOnClickListener(v->onBackPressed());top.addView(back,new LinearLayout.LayoutParams(dp(105),dp(44)));
   TextView heading=text("CÁMARA PRO",21,INK,true);heading.setGravity(Gravity.CENTER);top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));root.addView(top);
   TextView sub=text(preset.optString("name","").trim().isEmpty()?"Captura integrada · Android":preset.optString("name"),20,GOLD,true);space(root,sub,12);
   space(root,text("No es el procesamiento original Leica. Los parámetros se aplican si Android los admite.",13,MUTED,false),9);
   texture=new TextureView(this);
   root.addView(texture,new LinearLayout.LayoutParams(-1,dp(360)));
   status=text("Preparando cámara…",14,INK,false);space(root,status,9);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
   LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(13),dp(12),dp(13),dp(13));box.setBackground(surface(PANEL,LINE,14));root.addView(box);
   capabilities=text("Comprobando objetivos disponibles…",13,MUTED,false);box.addView(capabilities);
   lens=new Spinner(this);box.addView(lens,new LinearLayout.LayoutParams(-1,dp(48)));
   iso=field(box,"ISO",preset.optString("iso","Auto"));
   shutter=field(box,"Obturación",preset.optString("shutter","Auto"));
   wb=field(box,"Balance de blancos",preset.optString("wb","Auto"));
   ev=field(box,"EV (cuando la exposición es automática)",preset.optString("ev","0"));
   filterText=text("Filtro físico: "+preset.optString("filter","Sin filtro"),14,GOLD,true);space(box,filterText,10);
   chosen=text("Los rangos de la plantilla usan el primer valor como punto de partida. WB en Kelvin se aproxima al modo disponible. Enfoque continuo si se admite.",13,MUTED,false);space(box,chosen,12);
   capture=button("Disparar · guardar en Galería",true);capture.setEnabled(false);space(root,capture,12);capture.setOnClickListener(v->takePhoto());
   space(root,text("Las fotos se guardan en Pictures/Mi Fotografia Pro. Puedes importarlas a tu portafolio desde la galería. No se toca ninguna fotografía existente.",13,MUTED,false),6);
   texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
      public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){tryStart();}
      public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){transform();}
      public boolean onSurfaceTextureDestroyed(SurfaceTexture t){stopCameraAsync();return true;}
      public void onSurfaceTextureUpdated(SurfaceTexture t){}
   });
   enumerate();
   if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},REQUEST_CAMERA);
 }
 private int dp(float d){return Math.round(d*getResources().getDisplayMetrics().density);}
 private GradientDrawable surface(int fill,int line,int radius){GradientDrawable b=new GradientDrawable();b.setColor(fill);b.setCornerRadius(dp(radius));b.setStroke(dp(1),line);return b;}
 private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private void space(LinearLayout root,View view,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);root.addView(view,p);}
 private Button button(String s,boolean main){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextColor(main?BG:INK);b.setTextSize(15);b.setMinHeight(dp(48));b.setBackground(surface(main?GOLD:PANEL,main?GOLD:LINE,11));b.setPadding(dp(9),dp(11),dp(9),dp(11));return b;}
 private EditText field(LinearLayout box,String label,String val){space(box,text(label,13,MUTED,true),6);EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(INK);e.setTextSize(16);e.setPadding(dp(10),dp(5),dp(10),dp(5));e.setBackground(surface(BG,LINE,9));e.setText(val.trim().isEmpty()?"Auto":val);box.addView(e,new LinearLayout.LayoutParams(-1,dp(43)));return e;}
 private static boolean contains(int[] xs,int value){if(xs!=null)for(int x:xs)if(x==value)return true;return false;}
 private boolean manual(CameraInfo c){return c!=null&&contains(c.info.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES),CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)&&c.info.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)!=null&&c.info.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)!=null;}
 private void enumerate(){
   if(manager==null){capabilities.setText("No hay servicio de cámara.");return;}
   try{
     for(String id:manager.getCameraIdList()){
       CameraCharacteristics c=manager.getCameraCharacteristics(id);Integer facing=c.get(CameraCharacteristics.LENS_FACING);
       if(facing==null||facing!=CameraCharacteristics.LENS_FACING_BACK)continue;
       StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);if(map==null||map.getOutputSizes(ImageFormat.JPEG)==null||map.getOutputSizes(SurfaceTexture.class)==null)continue;
       float[] focal=c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);android.util.SizeF sensor=c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
       double eq=focal!=null&&focal.length>0&&sensor!=null&&sensor.getWidth()>0?36.0*focal[0]/sensor.getWidth():24.0;
       String label=String.format(Locale.ROOT,"%s · %.0f mm eq. · ID %s",eq<20?"Gran angular":eq>38?"Teleobjetivo":"Principal",eq,id);
       cameras.add(new CameraInfo(id,c,eq,label));
     }
     if(cameras.isEmpty()){capabilities.setText("No se han encontrado objetivos traseros disponibles para Camera2.");return;}
     cameras.sort(Comparator.comparingDouble(c->c.equivalent));
     String wanted=preset.optString("lens","").toLowerCase(Locale.ROOT);
     boolean tele=wanted.contains("tele")&&!wanted.contains("principal"),wide=wanted.contains("gran angular")&&!wanted.contains("principal");
     double target=tele?80:wide?14:24;double best=Double.MAX_VALUE;
     for(int i=0;i<cameras.size();i++){double d=Math.abs(Math.log(cameras.get(i).equivalent/target));if(d<best){best=d;chosenIndex=i;}}
     ArrayAdapter<CameraInfo> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,cameras);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);lens.setAdapter(adapter);lens.setSelection(chosenIndex,false);
     lens.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
       public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){if(pos==chosenIndex&&spinnerReady)return;chosenIndex=pos;spinnerReady=true;restart();}
       public void onNothingSelected(android.widget.AdapterView<?> a){}
     });
     updateCapabilities(cameras.get(chosenIndex));
   }catch(Exception e){capabilities.setText("No se pudo consultar la cámara: "+e.getClass().getSimpleName());}
 }
 private void updateCapabilities(CameraInfo c){
   String want=preset.optString("lens","");
   capabilities.setText((want.isEmpty()?"":("Plantilla: "+want+"\n"))+"Objetivos Camera2: "+cameras.size()+" · "+(manual(c)?"ISO y obturación manuales disponibles":"Exposición automática solamente"));
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==REQUEST_CAMERA){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){if(cameras.isEmpty())enumerate();tryStart();}else status.setText("Permiso de cámara no concedido. Puedes volver y utilizar Leica.");}}
 @Override protected void onResume(){super.onResume();resumed=true;thread=new HandlerThread("PremiumCamera");thread.start();handler=new Handler(thread.getLooper());tryStart();}
 @Override protected void onPause(){resumed=false;++generation;ready=false;busy=false;capture.setEnabled(false);Handler h=handler;HandlerThread t=thread;if(h!=null){h.removeCallbacksAndMessages(null);h.post(this::closeCamera);}if(t!=null){t.quitSafely();try{t.join(2000);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}}handler=null;thread=null;super.onPause();}
 private void tryStart(){if(!resumed||handler==null||!texture.isAvailable()||cameras.isEmpty()||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;restart();}
 private void restart(){
   if(!resumed||handler==null||!texture.isAvailable()||cameras.isEmpty()||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
   if(busy){status.setText("Espera a que termine el disparo.");return;}
   final CameraInfo c=cameras.get(chosenIndex);selected=c;updateCapabilities(c);ready=false;capture.setEnabled(false);status.setText("Abriendo "+c.label+"…");final int g=++generation;
   final SurfaceTexture st=texture.getSurfaceTexture();
   handler.post(()->{closeCamera();if(g!=generation||!resumed||st==null)return;open(c,st,g);});
 }
 private void stopCameraAsync(){int g=++generation;ready=false;capture.setEnabled(false);if(handler!=null)handler.post(this::closeCamera);}
 private void closeCamera(){if(session!=null){session.close();session=null;}if(device!=null){device.close();device=null;}if(reader!=null){reader.close();reader=null;}if(previewSurface!=null){previewSurface.release();previewSurface=null;}meterISO=null;meterTime=null;}
 private void say(String s){runOnUiThread(()->{if(resumed)status.setText(s);});}
 private void availability(boolean enabled){ready=enabled;runOnUiThread(()->{if(resumed)capture.setEnabled(enabled&&!busy);});}
 private static Size selectPreview(Size[] sizes){
   Size best=sizes[0];double score=Double.MAX_VALUE;
   for(Size s:sizes){double a=(double)s.getWidth()/s.getHeight();double x=Math.abs(a-4.0/3)*8+Math.abs(Math.log((double)s.getWidth()*s.getHeight()/(1280*960)));if(x<score){score=x;best=s;}}
   return best;
 }
 private static Size selectJpeg(Size[] sizes){
   Size best=sizes[0];long bestArea=0;
   for(Size s:sizes){long area=(long)s.getWidth()*s.getHeight();if(area<=26000000&&area>bestArea){best=s;bestArea=area;}}
   if(bestArea==0)for(Size s:sizes)if((long)s.getWidth()*s.getHeight()<(long)best.getWidth()*best.getHeight())best=s;
   return best;
 }
 private void transform(){
   if(previewSize==null||texture.getWidth()==0||texture.getHeight()==0)return;
   int rot=getWindowManager().getDefaultDisplay().getRotation();
   int w=texture.getWidth(),h=texture.getHeight();
   Matrix matrix=new Matrix();RectF view=new RectF(0,0,w,h),buffer=new RectF(0,0,previewSize.getHeight(),previewSize.getWidth());
   float cx=view.centerX(),cy=view.centerY();
   if(rot==Surface.ROTATION_90||rot==Surface.ROTATION_270){buffer.offset(cx-buffer.centerX(),cy-buffer.centerY());matrix.setRectToRect(view,buffer,Matrix.ScaleToFit.FILL);float scale=Math.max((float)h/previewSize.getHeight(),(float)w/previewSize.getWidth());matrix.postScale(scale,scale,cx,cy);matrix.postRotate(90*(rot-2),cx,cy);}
   else if(rot==Surface.ROTATION_180)matrix.postRotate(180,cx,cy);
   else {float ratio=(float)previewSize.getHeight()/previewSize.getWidth();float current=(float)w/h;if(current>ratio)matrix.postScale(1,current/ratio,cx,cy);else matrix.postScale(ratio/current,1,cx,cy);}
   texture.setTransform(matrix);
 }
 private void open(CameraInfo c,SurfaceTexture st,int g){
   try{
     StreamConfigurationMap m=c.info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
     previewSize=selectPreview(m.getOutputSizes(SurfaceTexture.class));Size jpeg=selectJpeg(m.getOutputSizes(ImageFormat.JPEG));
     st.setDefaultBufferSize(previewSize.getWidth(),previewSize.getHeight());previewSurface=new Surface(st);
     reader=ImageReader.newInstance(jpeg.getWidth(),jpeg.getHeight(),ImageFormat.JPEG,2);reader.setOnImageAvailableListener(r->onJpeg(r,g),handler);
     runOnUiThread(this::transform);
     manager.openCamera(c.id,new CameraDevice.StateCallback(){
       public void onOpened(CameraDevice d){if(g!=generation||!resumed){d.close();return;}device=d;configure(c,g);}
       public void onDisconnected(CameraDevice d){d.close();if(g==generation){availability(false);say("Cámara desconectada.");}}
       public void onError(CameraDevice d,int e){d.close();if(g==generation){availability(false);say("Android no pudo abrir este objetivo (error "+e+"). Prueba otro o vuelve a Leica.");}}
     },handler);
   }catch(Exception e){availability(false);say("No se pudo preparar la cámara: "+e.getClass().getSimpleName());}
 }
 private int focusMode(CameraInfo c){int[] modes=c.info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);return contains(modes,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)?CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE:contains(modes,CaptureRequest.CONTROL_AF_MODE_AUTO)?CaptureRequest.CONTROL_AF_MODE_AUTO:CaptureRequest.CONTROL_AF_MODE_OFF;}
 private void configure(CameraInfo c,int g){
   try{
     device.createCaptureSession(Arrays.asList(previewSurface,reader.getSurface()),new CameraCaptureSession.StateCallback(){
       public void onConfigured(CameraCaptureSession s){
         if(g!=generation||device==null||!resumed){s.close();return;}session=s;
         try{
           CaptureRequest.Builder b=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);b.addTarget(previewSurface);
           b.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);
           b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON);
           b.set(CaptureRequest.CONTROL_AF_MODE,focusMode(c));
           s.setRepeatingRequest(b.build(),new CameraCaptureSession.CaptureCallback(){
             @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest q,TotalCaptureResult r){
               Integer iso=r.get(CaptureResult.SENSOR_SENSITIVITY);Long time=r.get(CaptureResult.SENSOR_EXPOSURE_TIME);
               if(iso!=null&&time!=null){meterISO=iso;meterTime=time;}
             }
           },handler);availability(true);say("Cámara lista. La vista previa usa exposición automática; los valores se aplican al disparar.");
         }catch(Exception e){availability(false);say("No se pudo iniciar la vista previa.");}
       }
       public void onConfigureFailed(CameraCaptureSession s){availability(false);say("Este objetivo no admite vista previa y JPEG conjuntamente.");}
     },handler);
   }catch(Exception e){availability(false);say("No se pudo configurar la cámara.");}
 }
 private static int clamp(int x,Range<Integer> r){return Math.max(r.getLower(),Math.min(r.getUpper(),x));}
 private static long clamp(long x,Range<Long> r){return Math.max(r.getLower(),Math.min(r.getUpper(),x));}
 private static String wbName(int mode){switch(mode){case CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT:return "Incandescente";case CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT:return "Fluorescente";case CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT:return "Luz día";case CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT:return "Nublado";case CaptureRequest.CONTROL_AWB_MODE_SHADE:return "Sombra";default:return "Auto";}}
 private static int nearestWB(String value,int[] available){
   if(ProPreset.auto(value))return CaptureRequest.CONTROL_AWB_MODE_AUTO;
   String s=value.toLowerCase(Locale.ROOT);Integer k=ProPreset.kelvin(value);
   int ideal=s.contains("nubl")?CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT:s.contains("sombra")?CaptureRequest.CONTROL_AWB_MODE_SHADE:s.contains("fluor")?CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT:s.contains("incand")?CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT:s.contains("día")||s.contains("dia")?CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT:CaptureRequest.CONTROL_AWB_MODE_AUTO;
   if(k!=null){int[] temps={2850,4000,5500,6500,7500};int[] modes={CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT,CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT,CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,CaptureRequest.CONTROL_AWB_MODE_SHADE};int best=Integer.MAX_VALUE;for(int i=0;i<modes.length;i++)if(contains(available,modes[i])&&Math.abs(k-temps[i])<best){best=Math.abs(k-temps[i]);ideal=modes[i];}}
   return contains(available,ideal)?ideal:CaptureRequest.CONTROL_AWB_MODE_AUTO;
 }
 private int jpegOrientation(CameraInfo c){Integer sensor=c.info.get(CameraCharacteristics.SENSOR_ORIENTATION);int rot=getWindowManager().getDefaultDisplay().getRotation();int degrees=rot==Surface.ROTATION_90?90:rot==Surface.ROTATION_180?180:rot==Surface.ROTATION_270?270:0;return ((sensor==null?90:sensor)-degrees+360)%360;}
 private void takePhoto(){
   if(!ready||busy||handler==null||selected==null)return;
   if(Build.VERSION.SDK_INT<29){status.setText("El guardado directo de esta edición requiere Android 10 o superior.");return;}
   final Integer requestedIso;final Long requestedTime;final double requestedEv;final String requestedWB=wb.getText().toString();
   try{requestedIso=ProPreset.iso(iso.getText().toString());requestedTime=ProPreset.exposure(shutter.getText().toString());requestedEv=ProPreset.ev(ev.getText().toString());}catch(Exception e){status.setText(e.getMessage());return;}
   final CameraInfo c=selected;final int g=generation,orientation=jpegOrientation(c);
   if((requestedIso!=null||requestedTime!=null)&&!manual(c)){status.setText("Este objetivo no permite ISO/obturación manuales por Camera2. Selecciona otro o pon ambos en Auto.");return;}
   if((requestedIso==null)!=(requestedTime==null) && (meterISO==null||meterTime==null)){status.setText("Espera a que la cámara termine de medir la luz.");return;}
   busy=true;final int shot=++shotId;jpegReceived=false;resultReceived=false;lastApplied="";capture.setEnabled(false);lens.setEnabled(false);
   status.setText("Preparando disparo…");
   handler.post(()->capture(c,g,shot,orientation,requestedIso,requestedTime,requestedWB,requestedEv));
 }
 private void capture(CameraInfo c,int g,int shot,int orientation,Integer requestedIso,Long requestedTime,String requestedWB,double requestedEv){
   try{
     if(g!=generation||session==null||device==null)throw new IllegalStateException();
     CaptureRequest.Builder b=device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);b.addTarget(reader.getSurface());b.set(CaptureRequest.JPEG_ORIENTATION,orientation);b.set(CaptureRequest.JPEG_QUALITY,(byte)95);
     b.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);b.set(CaptureRequest.CONTROL_AF_MODE,focusMode(c));
     final int mode=nearestWB(requestedWB,c.info.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES));b.set(CaptureRequest.CONTROL_AWB_MODE,mode);
     String target;long waitMs=15000;
     if(requestedIso!=null||requestedTime!=null){
       Range<Integer> ir=c.info.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);Range<Long> tr=c.info.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
       double exposureProduct=(meterISO==null?100:meterISO)*(double)(meterTime==null?10000000L:meterTime);
       int i=requestedIso==null?clamp((int)Math.min(Integer.MAX_VALUE,Math.round(exposureProduct/clamp(requestedTime,tr))),ir):clamp(requestedIso,ir);
       long t=requestedTime==null?clamp(Math.round(exposureProduct/i),tr):clamp(requestedTime,tr);
       b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF);b.set(CaptureRequest.SENSOR_SENSITIVITY,i);b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,t);
       Long maxFrame=c.info.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION);
       long duration=Math.max(t,33333333L);if(maxFrame!=null)duration=Math.min(duration,maxFrame);
       b.set(CaptureRequest.SENSOR_FRAME_DURATION,duration);
       target="ISO "+i+" · "+ProPreset.shutterText(t)+(requestedIso==null||requestedTime==null?" · valor Auto estimado con medición previa":"")+(requestedEv!=0?" · EV no aplicado en manual":"");
       if((requestedIso!=null&&i!=requestedIso)||(requestedTime!=null&&t!=requestedTime))target+=" · limitado al rango del sensor";
       waitMs=Math.max(waitMs,t/1000000+15000);
     }else{
       b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON);
       Range<Integer> range=c.info.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);Rational step=c.info.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
       if(range!=null&&step!=null&&step.doubleValue()>0)b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,clamp((int)Math.round(requestedEv/step.doubleValue()),range));
       target="Exposición automática";
     }
     final String applied=target+" · WB "+wbName(mode)+(ProPreset.kelvin(requestedWB)!=null?" (aproximado)":"");
     say("Disparando: "+applied);
     session.stopRepeating();
     session.capture(b.build(),new CameraCaptureSession.CaptureCallback(){
       @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest q,TotalCaptureResult r){
         if(g!=generation||shot!=shotId||!busy)return;
         Integer realIso=r.get(CaptureResult.SENSOR_SENSITIVITY);Long realTime=r.get(CaptureResult.SENSOR_EXPOSURE_TIME);Integer realWB=r.get(CaptureResult.CONTROL_AWB_MODE);
         lastApplied="Aplicado: "+(realIso==null?"ISO sin confirmar":"ISO "+realIso)+" · "+(realTime==null?"tiempo sin confirmar":ProPreset.shutterText(realTime))+" · WB "+(realWB==null?"sin confirmar":wbName(realWB))+(ProPreset.kelvin(requestedWB)!=null?" (modo aproximado)":"");
         resultReceived=true;finishIfReady(g);
       }
       @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest q,CaptureFailure f){if(g==generation&&shot==shotId&&busy)recover("No se pudo realizar el disparo. No se ha modificado la galería.",g);}
     },handler);
     handler.postDelayed(()->{if(g==generation&&shot==shotId&&busy)recover(jpegReceived?"Foto guardada; parámetros no confirmados.":"El disparo no terminó a tiempo.",g);},waitMs);
   }catch(Exception e){recover("No se pudo aplicar la plantilla: "+e.getClass().getSimpleName(),g);}
 }
 private void onJpeg(ImageReader r,int g){
   try(Image photo=r.acquireNextImage()){
     if(photo==null||g!=generation||!busy)return;
     ByteBuffer bytes=photo.getPlanes()[0].getBuffer();byte[] jpeg=new byte[bytes.remaining()];bytes.get(jpeg);
     Uri uri=null;
     try{
       ContentValues values=new ContentValues();values.put(MediaStore.Images.Media.DISPLAY_NAME,"MI_FOTOGRAFIA_PRO_"+System.currentTimeMillis()+".jpg");values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Mi Fotografia Pro");values.put(MediaStore.Images.Media.IS_PENDING,1);
       uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new java.io.IOException();
       try(OutputStream o=getContentResolver().openOutputStream(uri)){if(o==null)throw new java.io.IOException();o.write(jpeg);}
       ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);if(getContentResolver().update(uri,done,null,null)<=0)throw new java.io.IOException();
       jpegReceived=true;finishIfReady(g);
     }catch(Exception ex){if(uri!=null)try{getContentResolver().delete(uri,null,null);}catch(Exception ignored){}recover("No se pudo guardar la nueva fotografía. Comprueba el espacio disponible.",g);}
   }catch(Exception e){if(g==generation&&busy)recover("No se pudo recibir la fotografía.",g);}
 }
 @Override public void onBackPressed(){if(busy){status.setText("Espera a que termine el disparo.");return;}super.onBackPressed();}
 private void finishIfReady(int g){if(jpegReceived&&resultReceived&&g==generation&&busy)recover("Foto guardada en Galería. "+lastApplied,g);}
 private void recover(String msg,int g){
   if(g!=generation)return;busy=false;
   runOnUiThread(()->{if(!resumed)return;lens.setEnabled(true);status.setText(msg);capture.setEnabled(false);});
   // Restart the preview, preserving the selected lens and user-entered values.
   if(session!=null&&device!=null){
     try{
       CaptureRequest.Builder p=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);p.addTarget(previewSurface);p.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);p.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON);p.set(CaptureRequest.CONTROL_AF_MODE,focusMode(selected));
       session.setRepeatingRequest(p.build(),new CameraCaptureSession.CaptureCallback(){@Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest q,TotalCaptureResult r){Integer i=r.get(CaptureResult.SENSOR_SENSITIVITY);Long t=r.get(CaptureResult.SENSOR_EXPOSURE_TIME);if(i!=null&&t!=null){meterISO=i;meterTime=t;}}},handler);
       availability(true);
     }catch(Exception e){availability(false);say(msg+" Vuelve a abrir la cámara para continuar.");}
   }
 }
}
