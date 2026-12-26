package com.azizhabibi.futsalpro;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import java.io.File;

public class MainActivity extends Activity {
    private static final String HOST = "futsalpro.azizhabibistore.com";
    private static final String HOME = "https://" + HOST + "/";
    private static final int PICK = 1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private SwipeRefreshLayout swipe;
    private LinearLayout offline, splash;
    private TextView banner;
    private ValueCallback<Uri[]> fileCallback;
    private String currentUrl = HOME;
    private boolean failed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(11, 61, 46));
        root.setFitsSystemWindows(true);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.WHITE);

        banner = text("حالت آفلاین: نسخهٔ ذخیره‌شده (برای تازه‌سازی پایین بکشید)", 13, Color.BLACK);
        banner.setBackgroundColor(Color.rgb(250, 204, 21));
        banner.setVisibility(View.GONE);
        page.addView(banner, new LinearLayout.LayoutParams(-1, -2));

        web = new WebView(this);
        swipe = new SwipeRefreshLayout(this);
        swipe.addView(web);
        swipe.setOnChildScrollUpCallback((p, c) -> web.getScrollY() > 0);
        swipe.setOnRefreshListener(() -> open(currentUrl));
        page.addView(swipe, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(page);

        offline = column(Color.rgb(244, 247, 245));
        offline.addView(text("📡", 64, Color.BLACK));
        offline.addView(text("اتصال انترنت قطع است", 22, Color.rgb(22, 58, 44)));
        offline.addView(text("انترنت خود را وصل کنید و دوباره کوشش کنید.", 15, Color.DKGRAY));
        Button retry = new Button(this);
        retry.setText("تلاش دوباره");
        retry.setOnClickListener(v -> open(currentUrl));
        offline.addView(retry, new LinearLayout.LayoutParams(-2, -2));
        offline.setVisibility(View.GONE);
        root.addView(offline);

        splash = column(Color.rgb(11, 61, 46));
        splash.addView(text("⚽", 72, Color.WHITE));
        splash.addView(text("فوتسال پرو", 30, Color.WHITE));
        splash.addView(text("رزرو میدان فوتسال", 16, Color.rgb(250, 204, 21)));
        splash.addView(new ProgressBar(this), new LinearLayout.LayoutParams(-2, -2));
        root.addView(splash);
        setContentView(root);

        setupWeb();
        open(HOME);
        handler.postDelayed(this::hideSplash, 4000);
    }

    private void setupWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setAllowFileAccess(true); // needed to open saved offline pages
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                Uri u = r.getUrl();
                if ("https".equals(u.getScheme()) && HOST.equalsIgnoreCase(u.getHost())) {
                    if (online()) return false;
                    open(u.toString());
                    return true;
                }
                openOutside(u);
                return true;
            }

            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
                failed = false;
                if (url.startsWith("https://")) {
                    currentUrl = url;
                    banner.setVisibility(View.GONE);
                    offline.setVisibility(View.GONE);
                }
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                failed = true;
                showSaved(r.getUrl().toString());
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                swipe.setRefreshing(false);
                hideSplash();
                if (!failed && url.startsWith(HOME) && online()) {
                    // wait for content loaded by JavaScript, then keep a copy
                    handler.postDelayed(() -> save(url), 2500);
                }
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent i = params.createIntent();
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                try {
                    startActivityForResult(i, PICK);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });
    }

    private void open(String url) {
        currentUrl = url;
        if (online()) {
            offline.setVisibility(View.GONE);
            banner.setVisibility(View.GONE);
            web.loadUrl(url);
        } else {
            showSaved(url);
        }
    }

    private void showSaved(String url) {
        currentUrl = url;
        swipe.setRefreshing(false);
        hideSplash();
        File f = saved(url);
        if (f.exists()) {
            offline.setVisibility(View.GONE);
            banner.setVisibility(View.VISIBLE);
            web.loadUrl(Uri.fromFile(f).toString());
        } else {
            offline.setVisibility(View.VISIBLE);
        }
    }

    private File saved(String url) {
        return new File(getFilesDir(), "page_" + Integer.toHexString(url.split("#")[0].hashCode()) + ".mht");
    }

    private void save(String url) {
        String path = Uri.parse(url).getPath();
        // private pages are never stored
        if (path != null && (path.startsWith("/login") || path.startsWith("/admin"))) return;
        if (url.equals(web.getUrl())) web.saveWebArchive(saved(url).getAbsolutePath());
    }

    private boolean online() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        NetworkCapabilities c = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void openOutside(Uri u) {
        String scheme = u.getScheme() == null ? "" : u.getScheme();
        Intent i;
        if (scheme.equals("tel")) i = new Intent(Intent.ACTION_DIAL, u);
        else if (scheme.equals("https") || scheme.equals("http") || scheme.equals("mailto")
                || scheme.equals("sms") || scheme.equals("whatsapp") || scheme.equals("geo"))
            i = new Intent(Intent.ACTION_VIEW, u);
        else return;
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "اپ مناسب پیدا نشد", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || fileCallback == null) return;
        Uri[] uris = WebChromeClient.FileChooserParams.parseResult(result, data);
        if (result == RESULT_OK && data != null && data.getClipData() != null) {
            uris = new Uri[data.getClipData().getItemCount()];
            for (int n = 0; n < uris.length; n++) uris[n] = data.getClipData().getItemAt(n).getUri();
        }
        fileCallback.onReceiveValue(uris);
        fileCallback = null;
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) {
            offline.setVisibility(View.GONE);
            banner.setVisibility(online() ? View.GONE : View.VISIBLE);
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        web.destroy();
        super.onDestroy();
    }

    private void hideSplash() {
        if (splash.getVisibility() == View.VISIBLE)
            splash.animate().alpha(0).setDuration(400).withEndAction(() -> splash.setVisibility(View.GONE));
    }

    private LinearLayout column(int color) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(color);
        l.setClickable(true);
        return l;
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(24, 12, 24, 12);
        return t;
    }
}
