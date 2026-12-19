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
    private volatile boolean paginaConfiable;

    private boolean esPaginaConfiable(Uri uri) {
        return uri != null
                && "https".equalsIgnoreCase(uri.getScheme())
                && "anfebolivar2-lab.github.io".equalsIgnoreCase(uri.getHost())
                && uri.getPath() != null
                && uri.getPath().startsWith("/cierre-caja");
    }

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
        ajustes.setAllowFileAccess(false);
        ajustes.setAllowFileAccessFromFileURLs(false);
        ajustes.setAllowUniversalAccessFromFileURLs(false);
        ajustes.setAllowContentAccess(true);
        ajustes.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        ajustes.setCacheMode(WebSettings.LOAD_DEFAULT);
        ajustes.setUserAgentString(ajustes.getUserAgentString() + " CierreCajaApp");

        web.addJavascriptInterface(new Puente(), "AndroidApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                paginaConfiable = esPaginaConfiable(Uri.parse(url));
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (esPaginaConfiable(uri)) return false;
                String scheme = uri.getScheme();
                if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return true;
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
                String tipo = "image/*";
                String[] aceptados = params.getAcceptTypes();
                if (aceptados != null) {
                    for (String t : aceptados) {
                        if (t != null && t.toLowerCase().contains("json")) tipo = "*/*";
                    }
                }
                intent.setType(tipo);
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

    private static boolean mimePermitido(String mime) {
        return "image/png".equals(mime) || "image/jpeg".equals(mime)
                || "application/pdf".equals(mime)
                || "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet".equals(mime);
    }

    private static String nombreLimpio(String nombre) {
        nombre = nombre == null ? "" : nombre.replace('\\', '/');
        nombre = nombre.substring(nombre.lastIndexOf('/') + 1).replace("..", "");
        nombre = nombre.replaceAll("[^\\p{L}\\p{N}._-]", "");
        if (nombre.length() > 80) nombre = nombre.substring(0, 80);
        return nombre.isEmpty() ? "cierre" : nombre;
    }

    // Abre WhatsApp con el archivo adjunto: en el chat de ese número, o con la lista de contactos si no hay número
    private void abrirWhatsapp(Uri archivo, String mime, String numero) {
        String[] paquetes = { "com.whatsapp", "com.whatsapp.w4b" };
        for (String paquete : paquetes) {
            Intent enviar = new Intent(Intent.ACTION_SEND);
            enviar.setType(mime);
            enviar.setPackage(paquete);
            enviar.putExtra(Intent.EXTRA_STREAM, archivo);
            if (!numero.isEmpty()) enviar.putExtra("jid", numero + "@s.whatsapp.net");   // vacío: WhatsApp deja escoger el contacto
            enviar.setClipData(ClipData.newRawUri("", archivo));
            enviar.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                startActivity(enviar);
                return;
            } catch (ActivityNotFoundException ignored) {
            }
        }
        Toast.makeText(this, "No se encontró WhatsApp en este celular.", Toast.LENGTH_LONG).show();
    }

    private class Puente {
        // Número de versión de la app instalada (para avisar si hay una más nueva)
        @JavascriptInterface
        public int versionApp() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            } catch (Exception e) {
                return 0;
            }
        }

        @JavascriptInterface
        public void copiar(String texto) {
            if (!paginaConfiable) return;
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Cierre de caja", texto));
        }

        // Guarda el archivo en Descargas y abre el chat de WhatsApp de ese número con el archivo adjunto
        @JavascriptInterface
        public boolean enviarWhatsapp(String nombre, String mime, String base64, String numero) {
            try {
                if (!paginaConfiable) return false;
                if (!mimePermitido(mime)) return false;
                if (numero == null || !(numero.isEmpty() || numero.matches("[0-9]{11,15}"))) return false;
                if (base64 == null || base64.length() > 15 * 1024 * 1024) return false;
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
                final String nombreSeguro = nombreLimpio(nombre);
                byte[] datos = Base64.decode(base64, Base64.DEFAULT);
                if (datos.length > 15 * 1024 * 1024) return false;

                ContentValues valores = new ContentValues();
                valores.put(MediaStore.Downloads.DISPLAY_NAME, nombreSeguro);
                valores.put(MediaStore.Downloads.MIME_TYPE, mime);
                valores.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                final Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores);
                if (uri == null) return false;
                try (OutputStream salida = getContentResolver().openOutputStream(uri)) {
                    salida.write(datos);
                }
                final String destino = numero;
                final String tipo = mime;
                runOnUiThread(() -> abrirWhatsapp(uri, tipo, destino));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        // Guarda la imagen, el PDF o el Excel en Descargas y ofrece compartirlo
        @JavascriptInterface
        public boolean guardarArchivo(String nombre, String mime, String base64) {
            try {
                if (!paginaConfiable) return false;
                if (!("image/png".equals(mime) || "image/jpeg".equals(mime)
                        || "application/pdf".equals(mime)
                        || "application/json".equals(mime)
                        || "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet".equals(mime))) return false;
                if (base64 == null || base64.length() > 15 * 1024 * 1024) return false;
                nombre = nombre == null ? "" : nombre.replace('\\', '/');
                nombre = nombre.substring(nombre.lastIndexOf('/') + 1).replace("..", "");
                nombre = nombre.replaceAll("[^\\p{L}\\p{N}._-]", "");
                if (nombre.length() > 80) nombre = nombre.substring(0, 80);
                if (nombre.isEmpty()) nombre = "cierre";
                final String nombreSeguro = nombre;
                byte[] datos = Base64.decode(base64, Base64.DEFAULT);
                if (datos.length > 15 * 1024 * 1024) return false;
                Uri uri;

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues valores = new ContentValues();
                    valores.put(MediaStore.Downloads.DISPLAY_NAME, nombreSeguro);
                    valores.put(MediaStore.Downloads.MIME_TYPE, mime);
                    valores.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, valores);
                    if (uri == null) return false;
                    try (OutputStream salida = getContentResolver().openOutputStream(uri)) {
                        salida.write(datos);
                    }
                } else {
                    File carpeta = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (carpeta == null) return false;
                    File archivo = new File(carpeta, nombreSeguro);
                    try (FileOutputStream salida = new FileOutputStream(archivo)) {
                        salida.write(datos);
                    }
                    uri = null;
                }

                final Uri compartir = uri;
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "Guardado en Descargas: " + nombreSeguro, Toast.LENGTH_LONG).show();
                    if (compartir != null) {
                        Intent enviar = new Intent(Intent.ACTION_SEND);
                        enviar.setType(mime);
                        enviar.putExtra(Intent.EXTRA_STREAM, compartir);
                        enviar.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            startActivity(Intent.createChooser(enviar, "Compartir " + nombreSeguro));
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
