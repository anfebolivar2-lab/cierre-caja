package co.tokala.cierrecaja;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {

    // La app carga la página publicada: cuando se actualiza la página, se actualiza la app.
    private static final String URL_APP = "https://anfebolivar2-lab.github.io/cierre-caja/";
    private static final int ELEGIR_FOTOS = 10;

    private WebView web;
    private ValueCallback<Uri[]> esperaFotos;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.parseColor("#0f1210"));
        getWindow().setNavigationBarColor(Color.parseColor("#0f1210"));

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0f1210"));
        setContentView(web);

        WebSettings ajustes = web.getSettings();
        ajustes.setJavaScriptEnabled(true);
        ajustes.setDomStorageEnabled(true);
        ajustes.setCacheMode(WebSettings.LOAD_DEFAULT);
        ajustes.setUserAgentString(ajustes.getUserAgentString() + " CierreCajaApp");

        web.addJavascriptInterface(new Puente(), "AndroidApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri.toString().startsWith(URL_APP)) return false;
                // WhatsApp, GitHub y otros enlaces se abren por fuera
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (ActivityNotFoundException ignored) {
                }
                return true;
            }
        });

        // Permite escoger una o varias fotos desde la galería
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (esperaFotos != null) esperaFotos.onReceiveValue(null);
                esperaFotos = callback;

                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }

                try {
                    startActivityForResult(Intent.createChooser(intent, "Escoger fotos"), ELEGIR_FOTOS);
                } catch (ActivityNotFoundException e) {
                    esperaFotos = null;
                    return false;
                }
                return true;
            }
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(URL_APP);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != ELEGIR_FOTOS || esperaFotos == null) return;

        Uri[] fotos = null;
        if (resultCode == RESULT_OK && data != null) {
            ClipData varias = data.getClipData();
            if (varias != null) {
                fotos = new Uri[varias.getItemCount()];
                for (int i = 0; i < varias.getItemCount(); i++) {
                    fotos[i] = varias.getItemAt(i).getUri();
                }
            } else if (data.getData() != null) {
                fotos = new Uri[]{data.getData()};
            }
        }
        esperaFotos.onReceiveValue(fotos);
        esperaFotos = null;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    private class Puente {
        @JavascriptInterface
        public void copiar(String texto) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Cierre de caja", texto));
        }

        // Guarda la imagen, el PDF o el Excel en Descargas y ofrece compartirlo
        @JavascriptInterface
        public boolean guardarArchivo(String nombre, String mime, String base64) {
            try {
                byte[] datos = Base64.decode(base64, Base64.DEFAULT);
                Uri uri;

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues valores = new ContentValues();
                    valores.put(MediaStore.Downloads.DISPLAY_NAME, nombre);
                    valores.put(MediaStore.Downloads.MIME_TYPE, mime);
                    valores.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores);
                    if (uri == null) return false;
                    try (OutputStream salida = getContentResolver().openOutputStream(uri)) {
                        salida.write(datos);
                    }
                } else {
                    File carpeta = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    File archivo = new File(carpeta, nombre);
                    try (FileOutputStream salida = new FileOutputStream(archivo)) {
                        salida.write(datos);
                    }
                    uri = null;
                }

                final Uri compartir = uri;
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "Guardado en Descargas: " + nombre, Toast.LENGTH_LONG).show();
                    if (compartir != null) {
                        Intent enviar = new Intent(Intent.ACTION_SEND);
                        enviar.setType(mime);
                        enviar.putExtra(Intent.EXTRA_STREAM, compartir);
                        enviar.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            startActivity(Intent.createChooser(enviar, "Compartir " + nombre));
                        } catch (ActivityNotFoundException ignored) {
                        }
                    }
                });
                return true;
            } catch (Exception e) {
                return false;
            }
        }
    }
}
