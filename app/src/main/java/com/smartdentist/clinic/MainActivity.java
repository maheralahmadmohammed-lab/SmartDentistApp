package com.smartdentist.clinic;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.ActionMode;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends AppCompatActivity {
  private static final int REQ_EXPORT_BACKUP = 1001;
  private static final int REQ_IMPORT_BACKUP = 1002;

  private WebView webView;
  private String pendingBackupJson = "";

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    webView = new WebView(this) {
      @Override
      public ActionMode startActionMode(ActionMode.Callback callback) {
        return null;
      }

      @Override
      public ActionMode startActionMode(ActionMode.Callback callback, int type) {
        return null;
      }
    };

    webView.setOnLongClickListener(v -> true);
    webView.setLongClickable(false);
    webView.setHapticFeedbackEnabled(false);

    WebSettings settings = webView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(true);

    webView.addJavascriptInterface(new BackupBridge(), "AndroidBackupBridge");

    webView.setWebViewClient(new WebViewClient() {
      @Override
      public void onPageFinished(WebView view, String url) {
        String lockCssJs =
            "(function(){"
            + "var s=document.createElement('style');"
            + "s.innerHTML='*{-webkit-user-select:none!important;user-select:none!important;-webkit-touch-callout:none!important;}';"
            + "document.head.appendChild(s);"
            + "document.addEventListener('contextmenu',function(e){e.preventDefault();},true);"
            + "document.addEventListener('copy',function(e){e.preventDefault();},true);"
            + "})();";
        view.evaluateJavascript(lockCssJs, null);
      }
    });

    setContentView(webView);
    webView.loadUrl("https://smart-dentist-web.netlify.app");
  }

  public class BackupBridge {
    @JavascriptInterface
    public void exportBackup(String jsonData) {
      pendingBackupJson = jsonData != null ? jsonData : "";
      runOnUiThread(() -> {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "smart-dentist-backup.json");
        startActivityForResult(intent, REQ_EXPORT_BACKUP);
      });
    }

    @JavascriptInterface
    public void importBackup() {
      runOnUiThread(() -> {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        startActivityForResult(intent, REQ_IMPORT_BACKUP);
      });
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;

    Uri uri = data.getData();
    try {
      if (requestCode == REQ_EXPORT_BACKUP) {
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
          if (os != null) {
            os.write(pendingBackupJson.getBytes(StandardCharsets.UTF_8));
            os.flush();
          }
        }
        Toast.makeText(this, "تم حفظ النسخة الاحتياطية", Toast.LENGTH_SHORT).show();
      } else if (requestCode == REQ_IMPORT_BACKUP) {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = getContentResolver().openInputStream(uri);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
          String line;
          while ((line = br.readLine()) != null) {
            sb.append(line);
          }
        }
        String escaped = sb.toString()
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "");
        webView.evaluateJavascript("window.onAndroidBackupImported && window.onAndroidBackupImported('" + escaped + "');", null);
        Toast.makeText(this, "تم استيراد النسخة الاحتياطية", Toast.LENGTH_SHORT).show();
      }
    } catch (Exception e) {
      Toast.makeText(this, "تعذر إتمام العملية", Toast.LENGTH_SHORT).show();
    }
  }
}
