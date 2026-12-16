package com.ferhugar.mifotografia.premium;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.*;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class MainActivity extends Activity {
    private static final String HOST="fotografia.android.local";
    private static final String HOME="https://"+HOST+"/premium.html";
    private static final int PICK=1001,SAVE=1002;
    private static final String XIAOMI="com.android.camera";
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private final Object saveLock=new Object();
    private String saveState="idle";
    private OutputStream out;
    private ZipOutputStream zip;
    private boolean zipMode,entryOpen;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(0xff141619);getWindow().setNavigationBarColor(0xff141619);
        web=new WebView(this);web.setBackgroundColor(0xff111214);setContentView(web);
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(false);settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSupportMultipleWindows(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        web.addJavascriptInterface(new Bridge(),"AndroidPremium");
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                Uri uri=req.getUrl();
                if("https".equals(uri.getScheme())&&HOST.equals(uri.getHost())&&"GET".equals(req.getMethod())){
                    String path=uri.getPath();
                    if(path!=null&&Arrays.asList("/premium.html","/backup-reader.js","/native-adapter.js","/premium-192.png").contains(path)){
                        try{
                            String mime=path.endsWith(".html")?"text/html":path.endsWith(".js")?"application/javascript":"image/png";
                            WebResourceResponse res=new WebResourceResponse(mime,path.endsWith(".png")?null:"UTF-8",getAssets().open(path.substring(1)));
                            Map<String,String> headers=new HashMap<>();
                            headers.put("Content-Security-Policy","default-src 'self' data: blob:; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self' data: blob:; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'");
                            headers.put("X-Content-Type-Options","nosniff");headers.put("Cache-Control","no-store");res.setResponseHeaders(headers);
                            return res;
                        }catch(IOException ignored){}
                    }
                }
                // Do not load scripts or other resources from the web into the native bridge.
                return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
                if(req.isForMainFrame()&&req.hasGesture())external(req.getUrl().toString());
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params){
                if(picker!=null)picker.onReceiveValue(null);
                picker=cb;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                String[] accept=params.getAcceptTypes();
                boolean onlyImages=accept!=null&&accept.length>0;
                for(String a:accept==null?new String[0]:accept)if(a==null||!a.startsWith("image/"))onlyImages=false;
                i.setType(onlyImages?"image/*":"*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);
                try{startActivityForResult(i,PICK);}catch(Exception e){picker.onReceiveValue(null);picker=null;toast("No se pudo abrir el selector de archivos.");}
                return true;
            }
        });
        web.loadUrl(HOME);
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private boolean launch(Intent i){try{startActivity(i);return true;}catch(Exception e){return false;}}
    private void openCamera(boolean system){
        if(!system){
            Intent l=getPackageManager().getLaunchIntentForPackage(XIAOMI);
            if(l!=null&&launch(l))return;
            if(launch(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).setPackage(XIAOMI)))return;
        }
        if(!launch(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))toast("No se pudo abrir la cámara.");
    }
    private void external(String url){
        try{
            Uri u=Uri.parse(url);String host=u.getHost();
            if(!"https".equals(u.getScheme())||host==null)return;
            if(!(host.equals("www.google.com")&&u.getPath().startsWith("/maps/"))&&!(host.equals("ferhugar.github.io")&&u.getPath().startsWith("/fernando-mi-fotografia/")))return;
            if(!launch(new Intent(Intent.ACTION_VIEW,u)))toast("No se pudo abrir el enlace.");
        }catch(Exception e){toast("No se pudo abrir el enlace.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK){
            ValueCallback<Uri[]> cb=picker;picker=null;if(cb==null)return;
            ArrayList<Uri> uris=new ArrayList<>();
            if(result==RESULT_OK&&data!=null){
                ClipData clips=data.getClipData();
                if(clips!=null)for(int n=0;n<clips.getItemCount();n++){Uri u=clips.getItemAt(n).getUri();if(u!=null&&"content".equals(u.getScheme()))uris.add(u);}
                else if(data.getData()!=null&&"content".equals(data.getData().getScheme()))uris.add(data.getData());
            }
            cb.onReceiveValue(uris.isEmpty()?null:uris.toArray(new Uri[0]));
        }else if(request==SAVE){
            synchronized(saveLock){
                if(!"waiting".equals(saveState))return;
                if(result!=RESULT_OK||data==null||data.getData()==null){saveState="cancelled";return;}
                try{
                    Uri uri=data.getData();if(!"content".equals(uri.getScheme()))throw new IOException();
                    OutputStream raw=getContentResolver().openOutputStream(uri,"w");if(raw==null)throw new IOException();
                    out=new BufferedOutputStream(raw,65536);
                    if(zipMode){zip=new ZipOutputStream(out);zip.setLevel(0);out=zip;}
                    saveState="ready";
                }catch(Exception e){closeOutput();saveState="error";}
            }
        }
    }
    private void closeOutput(){
        try{if(out!=null)out.close();}catch(IOException ignored){}
        out=null;zip=null;entryOpen=false;
    }
    public final class Bridge {
        @JavascriptInterface public void openCamera(boolean system){runOnUiThread(()->MainActivity.this.openCamera(system));}
        @JavascriptInterface public void openPro(String preset){if(preset==null||preset.length()>10000)return;runOnUiThread(()->{Intent i=new Intent(MainActivity.this,ProCameraActivity.class);i.putExtra("preset",preset);startActivity(i);});}
        @JavascriptInterface public void copySettings(String text){
            if(text==null||text.length()>20000)return;
            runOnUiThread(()->{ClipboardManager c=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);c.setPrimaryClip(ClipData.newPlainText("Ajustes fotográficos",text));toast("Ajustes copiados. Introdúcelos en Leica Pro.");});
        }
        @JavascriptInterface public void openExternal(String u){if(u!=null&&u.length()<10000)runOnUiThread(()->external(u));}
        @JavascriptInterface public boolean beginSave(String name,String mime,boolean asZip){
            synchronized(saveLock){
                if("waiting".equals(saveState)||"ready".equals(saveState))return false;
                closeOutput();saveState="waiting";zipMode=asZip;
            }
            final String filename=(name==null?"archivo":name.replaceAll("[/\\\\\u0000-\u001f]","_"));
            runOnUiThread(()->{
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(mime==null?"application/octet-stream":mime);i.putExtra(Intent.EXTRA_TITLE,filename);
                try{startActivityForResult(i,SAVE);}catch(Exception e){synchronized(saveLock){saveState="error";}}
            });
            return true;
        }
        @JavascriptInterface public String saveStatus(){synchronized(saveLock){return saveState;}}
        @JavascriptInterface public boolean writeChunk(String encoded){
            synchronized(saveLock){
                if(!"ready".equals(saveState)||out==null||(zipMode&&!entryOpen)||encoded==null||encoded.length()>300000)return false;
                try{out.write(Base64.decode(encoded,Base64.DEFAULT));return true;}catch(Exception e){closeOutput();saveState="error";return false;}
            }
        }
        @JavascriptInterface public boolean startZipEntry(String name){
            synchronized(saveLock){
                if(!"ready".equals(saveState)||zip==null||entryOpen||name==null||name.length()>1000||name.startsWith("/")||name.contains("../")||name.contains("\\"))return false;
                try{zip.putNextEntry(new ZipEntry(name));entryOpen=true;return true;}catch(IOException e){return false;}
            }
        }
        @JavascriptInterface public boolean endZipEntry(){
            synchronized(saveLock){if(!entryOpen||zip==null)return false;try{zip.closeEntry();entryOpen=false;return true;}catch(IOException e){return false;}}
        }
        @JavascriptInterface public boolean finishSave(){
            synchronized(saveLock){
                if(!"ready".equals(saveState)||out==null||entryOpen)return false;
                try{out.close();out=null;zip=null;saveState="done";return true;}catch(IOException e){closeOutput();saveState="error";return false;}
            }
        }
        @JavascriptInterface public void cancelSave(){synchronized(saveLock){closeOutput();saveState="cancelled";}}
    }
    @Override public void onBackPressed(){
        web.evaluateJavascript("(function(){const d=[...document.querySelectorAll('dialog[open]')].pop();if(d){if(d.dispatchEvent(new Event('cancel',{cancelable:true})))d.close();return true;}return false;})()",s->{if(!"true".equals(s))new AlertDialog.Builder(this).setMessage("¿Cerrar Mi Fotografía?").setNegativeButton("Continuar",null).setPositiveButton("Cerrar",(d,w)->finish()).show();});
    }
    @Override protected void onDestroy(){synchronized(saveLock){closeOutput();}if(picker!=null){picker.onReceiveValue(null);picker=null;}if(web!=null){web.removeJavascriptInterface("AndroidPremium");web.destroy();}super.onDestroy();}
}
