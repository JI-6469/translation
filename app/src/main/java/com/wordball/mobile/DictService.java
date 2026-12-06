package com.wordball.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 有道词典查询（与桌面版同一套接口），失败时退回备用词典 */
public final class DictService {

    public static final class Result {
        public String word = "";
        public String phonetic = "";
        public String source = "";
        public String error;
        public final List<String> defs = new ArrayList<>();
        public final List<String> examples = new ArrayList<>();

        public boolean ok() {
            return defs.size() > 0;
        }
    }

    public Result lookup(String query) {
        Result r = new Result();
        r.word = query;

        String q;
        try {
            q = URLEncoder.encode(query, "UTF-8");
        } catch (Exception e) {
            q = query;
        }

        try {
            String json = get("https://dict.youdao.com/jsonapi?q=" + q);
            parseYoudao(json, r);
            if (r.ok()) return r;
        } catch (Exception ignored) { }

        try {
            String json = get("http://dict.youdao.com/jsonapi?q=" + q);
            parseYoudao(json, r);
            if (r.ok()) return r;
        } catch (Exception ignored) { }

        try {
            String json = get("https://dict.youdao.com/suggest?num=3&doctype=json&q=" + q);
            parseSuggest(json, r);
            if (r.ok()) return r;
        } catch (Exception ignored) { }

        try {
            String json = get("https://api.dictionaryapi.dev/api/v2/entries/en/" + q);
            parseDictApi(json, r);
            if (r.ok()) return r;
        } catch (Exception ignored) { }

        if (r.defs.isEmpty()) {
            r.error = "没有查到这个词，检查一下网络或换个词试试。";
        }
        return r;
    }

    // ---------------- 解析 ----------------

    private void parseYoudao(String json, Result r) {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject ec = root.optJSONObject("ec");
            if (ec == null) return;
            JSONArray words = ec.optJSONArray("word");
            if (words == null || words.length() == 0) return;

            JSONObject w = words.getJSONObject(0);
            String us = w.optString("usphone", "");
            if (us.length() > 0) r.phonetic = us;

            JSONArray trs = w.optJSONArray("trs");
            if (trs != null) {
                for (int i = 0; i < trs.length() && r.defs.size() < 5; i++) {
                    JSONArray tr = trs.optJSONObject(i).optJSONArray("tr");
                    if (tr == null) continue;
                    for (int j = 0; j < tr.length() && r.defs.size() < 5; j++) {
                        JSONObject l = tr.optJSONObject(j).optJSONObject("l");
                        if (l == null) continue;
                        Object inner = l.opt("i");
                        if (inner instanceof JSONArray) {
                            JSONArray arr = (JSONArray) inner;
                            for (int k = 0; k < arr.length() && r.defs.size() < 5; k++) {
                                String s = clean(arr.optString(k));
                                if (s.length() > 0) r.defs.add(s);
                            }
                        } else if (inner instanceof String) {
                            String s = clean((String) inner);
                            if (s.length() > 0) r.defs.add(s);
                        }
                    }
                }
            }

            JSONObject pairs = root.optJSONObject("blng_sents_part");
            if (pairs != null) {
                JSONArray sp = pairs.optJSONArray("sentence-pair");
                if (sp != null) {
                    for (int i = 0; i < sp.length() && r.examples.size() < 3; i++) {
                        JSONObject o = sp.optJSONObject(i);
                        String en = clean(o.optString("sentence", ""));
                        String zh = clean(o.optString("sentence-translation", ""));
                        if (en.length() > 3) r.examples.add(en + "\n" + zh);
                    }
                }
            }

            if (r.defs.size() > 0) r.source = "有道词典";
        } catch (Exception ignored) { }
    }

    private void parseSuggest(String json, Result r) {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject data = root.optJSONObject("data");
            if (data == null) return;
            JSONArray entries = data.optJSONArray("entries");
            if (entries == null) return;
            for (int i = 0; i < entries.length() && r.defs.size() < 4; i++) {
                JSONObject e = entries.getJSONObject(i);
                String explain = clean(e.optString("explain", ""));
                if (explain.length() > 0) r.defs.add(explain);
            }
            if (r.defs.size() > 0) r.source = "有道词典";
        } catch (Exception ignored) { }
    }

    private void parseDictApi(String json, Result r) {
        try {
            JSONArray arr = new JSONArray(json);
            if (arr.length() == 0) return;
            JSONObject first = arr.getJSONObject(0);
            String ph = first.optString("phonetic", "");
            if (ph.length() > 0) r.phonetic = ph;
            JSONArray meanings = first.optJSONArray("meanings");
            if (meanings == null) return;
            for (int i = 0; i < meanings.length() && r.defs.size() < 5; i++) {
                JSONObject m = meanings.getJSONObject(i);
                String pos = m.optString("partOfSpeech", "");
                JSONArray defs = m.optJSONArray("definitions");
                if (defs == null) continue;
                for (int j = 0; j < defs.length() && r.defs.size() < 5; j++) {
                    String d = clean(defs.getJSONObject(j).optString("definition", ""));
                    if (d.length() == 0) continue;
                    r.defs.add(pos.length() > 0 ? pos + ". " + d : d);
                }
            }
            if (r.defs.size() > 0) r.source = "dictionaryapi.dev";
        } catch (Exception ignored) { }
    }

    private static String clean(String s) {
        if (s == null) return "";
        String t = s.replace("<b>", "").replace("</b>", "")
                .replace("&nbsp;", " ").replace("&amp;", "&")
                .replace("\r", " ").replace("\n", " ").trim();
        while (t.contains("  ")) t = t.replace("  ", " ");
        return t;
    }

    // ---------------- HTTP ----------------

    private static String get(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(7000);
        conn.setReadTimeout(7000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
        conn.setRequestProperty("Accept", "application/json, text/plain, */*");
        conn.setInstanceFollowRedirects(true);

        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in == null) throw new Exception("http " + code);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
            conn.disconnect();
        }
    }
}
