package in.civiclens.app;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.IOException;
import java.util.Arrays;

public final class MainActivity extends Activity {
    static { System.loadLibrary("civiclens"); }
    private static native String section(int index, boolean title);
    private static native int destination(String url);
    private static native int selected(String url);
    private static native String recovery(String url);

    private static final int PAPER=0xfffffcf4, INK=0xff22231e, BLUE=0xff0d60e2;
    private static final int LOCATION=11, PICK=12;
    private final TextView[] tabs = new TextView[5];
    private WebView web;
    private ProgressBar progress;
    private LinearLayout fallback;
    private String retry;
    private ValueCallback<Uri[]> picker;
    private Uri photo;
    private boolean video;
    private GeolocationPermissions.Callback geo;
    private String origin;

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAPER);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            getWindow().getInsetsController().setSystemBarsAppearance(24,24);
            root.setOnApplyWindowInsetsListener((view,insets)->{
                Insets padding = insets.getInsets(WindowInsets.Type.systemBars() |
                    WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(padding.left,padding.top,padding.right,padding.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            getWindow().setStatusBarColor(PAPER);
            getWindow().setNavigationBarColor(PAPER);
            root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }

        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
        root.addView(progress,-1,dp(3));
        FrameLayout stage = new FrameLayout(this);
        root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        web = new WebView(this);
        web.setBackgroundColor(PAPER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        stage.addView(web,-1,-1);
        fallback = new LinearLayout(this);
        fallback.setOrientation(LinearLayout.VERTICAL);
        fallback.setBackgroundColor(PAPER);
        fallback.setGravity(Gravity.CENTER);
        fallback.setVisibility(View.GONE);
        TextView message = new TextView(this);
        message.setGravity(Gravity.CENTER);
        message.setText("CivicLens is unavailable.\nCheck your connection and try again.");
        message.setTextSize(18);
        message.setTextColor(INK);
        message.setPadding(dp(20),0,dp(20),dp(18));
        fallback.addView(message);
        Button reload = new Button(this);
        reload.setText("Try again");
        reload.setOnClickListener(v -> open(recovery(retry)));
        fallback.addView(reload);
        stage.addView(fallback,-1,-1);
        addTabs(root);
        configureWeb();
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::back);
        if (state == null || web.restoreState(state)==null) open(section(0,false));
    }

    private void addTabs(LinearLayout root) {
        View rule = new View(this);
        rule.setBackgroundColor(0xffdcd9d1);
        root.addView(rule,-1,dp(1));
        LinearLayout bar = new LinearLayout(this);
        root.addView(bar,-1,-2);
        String[] icons = {"⌂","◎","＋","☆","○"};
        for (int i=0; i<tabs.length; i++) {
            final int index=i;
            String label=section(i,true);
            TextView tab = tabs[i] = new TextView(this);
            tab.setGravity(Gravity.CENTER);
            tab.setContentDescription(label);
            tab.setTypeface(Typeface.DEFAULT_BOLD);
            tab.setTextSize(12);
            tab.setPadding(0,dp(7),0,dp(8));
            android.text.SpannableString text = new android.text.SpannableString(icons[i]+"\n"+label);
            text.setSpan(new android.text.style.RelativeSizeSpan(1.65f),0,1,0);
            tab.setText(text);
            tab.setFocusable(true);
            tab.setOnClickListener(v -> open(section(index,false)));
            bar.addView(tab,new LinearLayout.LayoutParams(0,-2,1));
        }
        highlight(section(0,false));
    }

    private void highlight(String url) {
        int active = selected(url);
        for (int i=0;i<tabs.length;i++) {
            tabs[i].setSelected(i==active);
            tabs[i].setTextColor(i==active ? BLUE : INK);
            tabs[i].setBackgroundColor(i==active ? 0xffe7efff : PAPER);
        }
    }

    private void open(String url) {
        fallback.setVisibility(View.GONE);
        web.loadUrl(url);
    }

    private void back() {
        fallback.setVisibility(View.GONE);
        if (web.canGoBack()) web.goBack();
        else if (selected(web.getUrl())!=0) open(section(0,false));
        else finish();
    }
    @Override public void onBackPressed() { back(); }

    private void configureWeb() {
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setGeolocationEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                if (!req.isForMainFrame()) return false;
                Uri uri=req.getUrl();
                int route=destination(uri.toString());
                if (route==1) return false;
                if (route==0 || !req.hasGesture()) return true;
                String action=route==3 ? Intent.ACTION_DIAL :
                    route==4 ? Intent.ACTION_SENDTO : Intent.ACTION_VIEW;
                try { startActivity(new Intent(action,uri).addCategory(Intent.CATEGORY_BROWSABLE)); }
                catch (ActivityNotFoundException | SecurityException ex) {
                    Toast.makeText(MainActivity.this,"No app available for this link",Toast.LENGTH_SHORT).show();
                }
                return true;
            }
            @Override public void onPageStarted(WebView v,String url,Bitmap icon) {
                fallback.setVisibility(View.GONE);
                highlight(url);
            }
            @Override public void doUpdateVisitedHistory(WebView v,String url,boolean reload) {
                highlight(url);
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError error) {
                if (req.isForMainFrame()) failed(req);
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest req, WebResourceResponse res) {
                if (req.isForMainFrame() && res.getStatusCode()>=500) failed(req);
            }
            private void failed(WebResourceRequest req) {
                retry=req.getUrl().toString();
                fallback.setVisibility(View.VISIBLE);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view,int percent) {
                progress.setProgress(percent);
                progress.setAlpha(percent==100 ? 0 : 1);
            }
            @Override public void onGeolocationPermissionsShowPrompt(String site,GeolocationPermissions.Callback cb) {
                if (destination(site)!=1 || destination(web.getUrl())!=1 || geo!=null) {
                    cb.invoke(site,false,false);
                } else if (locationGranted()) cb.invoke(site,true,false);
                else {
                    origin=site;
                    geo=cb;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION},LOCATION);
                }
            }
            @Override public void onGeolocationPermissionsHidePrompt() { geo=null; }
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> result,FileChooserParams params) {
                if (destination(view.getUrl())!=1 || picker!=null) {
                    result.onReceiveValue(null);
                    return true;
                }
                picker=result;
                video=Arrays.toString(params.getAcceptTypes()).contains("video/");
                chooseMedia();
                return true;
            }
        });
    }

    private boolean locationGranted() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if (code==LOCATION && geo!=null) {
            geo.invoke(origin,locationGranted() && destination(web.getUrl())==1,false);
            geo=null;
        }
    }

    private void chooseMedia() {
        Intent files=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(video ? "*/*" : "image/*");
        if (video) files.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"});
        Intent chooser=Intent.createChooser(files,"Choose a photo or file");
        try {
            photo=PhotoProvider.create(this);
            Intent camera=new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT,photo)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            camera.setClipData(ClipData.newRawUri("Photo",photo));
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS,new Intent[]{camera});
        } catch (IOException ignored) { /* Keep the system picker available. */ }
        try { startActivityForResult(chooser,PICK); }
        catch (ActivityNotFoundException ex) { finishPicker(null); }
    }
    @Override protected void onActivityResult(int code,int status,Intent data) {
        super.onActivityResult(code,status,data);
        if (code!=PICK || picker==null) return;
        Uri chosen=null;
        if (status==RESULT_OK && destination(web.getUrl())==1) {
            if (photo!=null && PhotoProvider.resolve(this,photo).length()>0) chosen=photo;
            else if (data!=null && data.getData()!=null) {
                Uri uri=data.getData();
                if ("content".equals(uri.getScheme()) && !PhotoProvider.AUTHORITY.equals(uri.getAuthority())) {
                    try {
                        String type=getContentResolver().getType(uri);
                        if (type!=null && (type.startsWith("image/") || (video && type.startsWith("video/")))) chosen=uri;
                    } catch (SecurityException ignored) { /* Invalid grants are rejected. */ }
                }
            }
        }
        finishPicker(chosen);
    }
    private void finishPicker(Uri uri) {
        if (photo!=null) {
            revokeUriPermission(photo,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (!photo.equals(uri)) PhotoProvider.resolve(this,photo).delete();
            photo=null;
        }
        if (picker!=null) picker.onReceiveValue(uri==null ? null : new Uri[]{uri});
        picker=null;
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        web.saveState(state);
    }
    @Override protected void onPause() {
        web.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
    @Override protected void onDestroy() {
        finishPicker(null);
        if (geo!=null) geo.invoke(origin,false,false);
        ((ViewGroup)web.getParent()).removeView(web);
        web.destroy();
        super.onDestroy();
    }
}
