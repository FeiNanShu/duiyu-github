package com.feinanshu.duiyugithub;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * GitHub REST 封装。只用 HttpURLConnection，不引入任何第三方库。
 */
public class GhApi {

    public interface Cb {
        void ok(String body);

        void fail(int code, String msg);
    }

    public interface Prog {
        void onProgress(long done, long total);
    }

    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private String token = "";
    private String apiBase = "https://api.github.com";

    public void setToken(String t) {
        token = t == null ? "" : t.trim();
    }

    public String getToken() {
        return token;
    }

    public void setApiBase(String b) {
        if (b != null && b.trim().length() > 0) {
            String s = b.trim();
            if (s.endsWith("/")) {
                s = s.substring(0, s.length() - 1);
            }
            apiBase = s;
        }
    }

    public String apiBase() {
        return apiBase;
    }

    private void setMethod(HttpURLConnection c, String method) throws Exception {
        try {
            c.setRequestMethod(method);
        } catch (Exception e) {
            // HttpURLConnection 默认不接受 PATCH，用反射写字段绕过去
            java.lang.reflect.Field f = HttpURLConnection.class.getDeclaredField("method");
            f.setAccessible(true);
            f.set(c, method);
        }
    }

    private HttpURLConnection open(String method, String path) throws Exception {
        String url = path.startsWith("http") ? path : (apiBase + path);
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        setMethod(c, method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(45000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "DuiyuGithub/1.0 (Android)");
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        if (token.length() > 0) {
            c.setRequestProperty("Authorization", "Bearer " + token);
        }
        c.setInstanceFollowRedirects(true);
        return c;
    }

    public void get(String path, Cb cb) {
        req("GET", path, null, cb);
    }

    public void post(String path, String json, Cb cb) {
        req("POST", path, json, cb);
    }

    public void put(String path, String json, Cb cb) {
        req("PUT", path, json, cb);
    }

    public void patch(String path, String json, Cb cb) {
        req("PATCH", path, json, cb);
    }

    public void del(String path, String json, Cb cb) {
        req("DELETE", path, json, cb);
    }

    public void req(final String method, final String path, final String json, final Cb cb) {
        pool.execute(new Runnable() {
            public void run() {
                int code = -1;
                String body = "";
                String err = null;
                try {
                    HttpURLConnection c = open(method, path);
                    if (json != null) {
                        c.setDoOutput(true);
                        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                        byte[] data = json.getBytes("UTF-8");
                        c.setFixedLengthStreamingMode(data.length);
                        OutputStream os = c.getOutputStream();
                        os.write(data);
                        os.flush();
                        os.close();
                    }
                    code = c.getResponseCode();
                    InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    body = readAll(in);
                    c.disconnect();
                } catch (Exception e) {
                    err = e.getClass().getSimpleName() + ": " + e.getMessage();
                }
                final int fc = code;
                final String fb = body;
                final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (fc >= 200 && fc < 300) {
                            cb.ok(fb);
                        } else {
                            cb.fail(fc, fe != null ? fe : messageOf(fb, fc));
                        }
                    }
                });
            }
        });
    }

    public static class Res {
        public int code = -1;
        public String body = "";
        public String err = null;

        public boolean ok() {
            return code >= 200 && code < 300;
        }

        public String reason(String fallback) {
            if (err != null) {
                return err;
            }
            return fallback;
        }
    }

    /**
     * 同步请求，只在后台线程里用（整目录提交这种需要串行链路的场景）。
     */
    public Res sync(String method, String path, String json) {
        Res r = new Res();
        try {
            HttpURLConnection c = open(method, path);
            if (json != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] data = json.getBytes("UTF-8");
                c.setFixedLengthStreamingMode(data.length);
                OutputStream os = c.getOutputStream();
                os.write(data);
                os.flush();
                os.close();
            }
            r.code = c.getResponseCode();
            InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            r.body = readAll(in);
            c.disconnect();
        } catch (Exception e) {
            r.err = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return r;
    }

    /**
     * 同步下载原始内容（raw），用于单个文件保存。
     */
    public Res syncDownload(String accept, String path, File out) {
        Res r = new Res();
        try {
            HttpURLConnection c = open("GET", path);
            c.setRequestProperty("Accept", accept);
            c.setInstanceFollowRedirects(false);
            r.code = c.getResponseCode();
            int hops = 0;
            while (r.code >= 300 && r.code < 400 && hops < 6) {
                String loc = c.getHeaderField("Location");
                if (loc == null) {
                    break;
                }
                c.disconnect();
                c = open("GET", loc.startsWith("http") ? loc : (apiBase + loc));
                c.setRequestProperty("Accept", accept);
                c.setInstanceFollowRedirects(false);
                r.code = c.getResponseCode();
                hops++;
            }
            if (r.code >= 200 && r.code < 300) {
                InputStream in = c.getInputStream();
                FileOutputStream fo = new FileOutputStream(out);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    fo.write(buf, 0, n);
                }
                fo.flush();
                fo.close();
                in.close();
            } else {
                r.err = readAll(c.getErrorStream());
            }
            c.disconnect();
        } catch (Exception e) {
            r.err = e.getClass().getSimpleName() + ": " + e.getMessage();
            if (out.exists()) {
                out.delete();
            }
        }
        return r;
    }

    /**
     * 流式下载到文件，用于 zipball 和单个原始文件。
     */
    public void download(final String path, final File out, final Prog prog, final Cb cb) {
        pool.execute(new Runnable() {
            public void run() {
                int code = -1;
                String err = null;
                try {
                    HttpURLConnection c = open("GET", path);
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    c.setInstanceFollowRedirects(false);
                    code = c.getResponseCode();
                    int hops = 0;
                    while (code >= 300 && code < 400 && hops < 6) {
                        String loc = c.getHeaderField("Location");
                        if (loc == null) {
                            break;
                        }
                        c.disconnect();
                        c = open("GET", loc.startsWith("http") ? loc : (apiBase + loc));
                        c.setRequestProperty("Accept", "application/vnd.github+json");
                        c.setInstanceFollowRedirects(false);
                        code = c.getResponseCode();
                        hops++;
                    }
                    if (code >= 200 && code < 300) {
                        long total = c.getContentLength();
                        InputStream in = c.getInputStream();
                        FileOutputStream fo = new FileOutputStream(out);
                        byte[] buf = new byte[8192];
                        int n;
                        long done = 0;
                        while ((n = in.read(buf)) > 0) {
                            fo.write(buf, 0, n);
                            done += n;
                            if (prog != null) {
                                prog.onProgress(done, total);
                            }
                        }
                        fo.flush();
                        fo.close();
                        in.close();
                    } else {
                        err = messageOf(readAll(c.getErrorStream()), code);
                    }
                    c.disconnect();
                } catch (Exception e) {
                    err = e.getClass().getSimpleName() + ": " + e.getMessage();
                    if (out.exists()) {
                        out.delete();
                    }
                }
                final int fc = code;
                final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (fc >= 200 && fc < 300) {
                            cb.ok(out.getAbsolutePath());
                        } else {
                            cb.fail(fc, fe != null ? fe : "下载失败");
                        }
                    }
                });
            }
        });
    }

    private String readAll(InputStream in) {
        if (in == null) {
            return "";
        }
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            in.close();
            return bo.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private String messageOf(String body, int code) {
        if (body != null && body.length() > 0) {
            try {
                JSONObject o = new JSONObject(body);
                String m = o.optString("message", "");
                if (m.length() > 0) {
                    String doc = o.optString("documentation_url", "");
                    if (doc.length() > 0 && code == 403) {
                        return m + "（" + doc + "）";
                    }
                    return m;
                }
            } catch (Exception ignored) {
            }
        }
        if (code == 401) {
            return "令牌无效或已过期（401）";
        }
        if (code == 403) {
            return "没有权限或触发限流（403）";
        }
        if (code == 404) {
            return "不存在或没有权限（404）";
        }
        if (code == 422) {
            return "参数不合法（422）";
        }
        if (code <= 0) {
            return "网络连接失败，检查网络后重试";
        }
        return "HTTP " + code;
    }
}
