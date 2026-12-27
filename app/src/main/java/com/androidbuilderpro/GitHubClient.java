package com.androidbuilderpro;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Small GitHub REST client for the in-app cloud build. Blocking: call from a background thread only.
 * Pushes a project to a fresh branch with the Git Data API (no git binary needed), then finds the Actions run for
 * that commit, waits for it and downloads the APK artifact. The token is only ever sent to api.github.com.
 */
public final class GitHubClient {

    public interface Log {
        void line(String s);

        boolean cancelled();
    }

    public static final class Run {
        public long id;
        public String status = "";
        public String conclusion = "";
        public String url = "";
    }

    /** Package-private and non-final only so tests can point the client at a local mock server. */
    static String API = "https://api.github.com";
    private static final long MAX_TOTAL_BYTES = 40L * 1024 * 1024;
    private static final int MAX_FILES = 2000;

    private final String token;
    private final String owner;
    private final String repo;

    public GitHubClient(String token, String ownerRepo) {
        this.token = token;
        String[] p = ownerRepo.trim().split("/");
        if (p.length != 2 || p[0].length() == 0 || p[1].length() == 0) {
            throw new IllegalArgumentException("Repository must look like owner/name");
        }
        owner = p[0];
        repo = p[1];
    }

    private Map<String, String> headers() {
        Map<String, String> h = new HashMap<String, String>();
        h.put("Authorization", "Bearer " + token);
        h.put("Accept", "application/vnd.github+json");
        h.put("X-GitHub-Api-Version", "2022-11-28");
        h.put("User-Agent", "AndroidBuilderPro");
        h.put("Content-Type", "application/json");
        return h;
    }

    private String repoUrl(String tail) {
        return API + "/repos/" + owner + "/" + repo + tail;
    }

    private JSONObject call(String method, String url, JSONObject body, int... okCodes) throws IOException, JSONException {
        Net.Response r = Net.request(method, url, headers(), body == null ? null : body.toString(), 30000);
        boolean ok = r.code >= 200 && r.code < 300;
        for (int c : okCodes) if (r.code == c) ok = true;
        if (!ok) throw new IOException(describe(r));
        if (r.body.length() == 0 || r.body.trim().charAt(0) != '{') return new JSONObject();
        return new JSONObject(r.body);
    }

    private static String describe(Net.Response r) {
        String msg = "";
        try {
            msg = new JSONObject(r.body).optString("message", "");
        } catch (JSONException ignored) {
            // not JSON
        }
        String hint = "";
        if (r.code == 401) hint = " (token invalid or expired)";
        else if (r.code == 403) hint = " (token lacks permission, or rate limited)";
        else if (r.code == 404) hint = " (repository not found, or token cannot see it)";
        else if (r.code == 409) hint = " (repository is empty: create it with a README first)";
        return "GitHub HTTP " + r.code + (msg.length() > 0 ? ": " + msg : "") + hint;
    }

    // ---------------------------------------------------------------- account / repo

    /** Returns the login of the token's owner. */
    public String whoAmI() throws IOException, JSONException {
        return call("GET", API + "/user", null).optString("login", "?");
    }

    /** Checks the repo exists, is writable and returns its default branch. */
    public String checkRepo() throws IOException, JSONException {
        JSONObject r = call("GET", repoUrl(""), null);
        JSONObject perm = r.optJSONObject("permissions");
        if (perm != null && !perm.optBoolean("push", false)) {
            throw new IOException("This token has no write access to " + owner + "/" + repo);
        }
        return r.optString("default_branch", "main");
    }

    /** Creates a private repository with a README (needed: the Git Data API rejects empty repositories). */
    public static String createRepo(String token, String name) throws IOException, JSONException {
        Map<String, String> h = new HashMap<String, String>();
        h.put("Authorization", "Bearer " + token);
        h.put("Accept", "application/vnd.github+json");
        h.put("User-Agent", "AndroidBuilderPro");
        h.put("Content-Type", "application/json");
        JSONObject b = new JSONObject();
        b.put("name", name);
        b.put("private", true);
        b.put("auto_init", true);
        b.put("description", "Created by Android Builder Pro");
        Net.Response r = Net.request("POST", API + "/user/repos", h, b.toString(), 30000);
        if (r.code < 200 || r.code >= 300) throw new IOException(describe(r));
        return new JSONObject(r.body).optString("full_name", name);
    }

    // ---------------------------------------------------------------- push

    private static boolean isText(File f, byte[] data) {
        if (data.length == 0) return false; // empty files go through the blob API
        String n = f.getName().toLowerCase(Locale.US);
        int dot = n.lastIndexOf('.');
        String e = dot < 0 ? "" : n.substring(dot + 1);
        String[] text = {"java", "kt", "xml", "gradle", "properties", "md", "txt", "html", "htm", "css", "js", "json",
                "yml", "yaml", "pro", "cfg", "gitignore", "bat", "sh"};
        boolean known = n.equals("gradlew") || n.equals(".gitignore");
        for (String t : text) if (t.equals(e)) known = true;
        if (!known) return false;
        try {
            java.nio.charset.CharsetDecoder d = FileUtil.UTF8.newDecoder();
            d.onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
            d.decode(ByteBuffer.wrap(data));
            for (byte b : data) if (b == 0) return false;
            return true;
        } catch (CharacterCodingException ex) {
            return false;
        }
    }

    /**
     * Uploads the project as a new commit on a new branch and returns {commitSha, branchName}. If the project has no
     * workflow, {@code defaultWorkflow} is added to the commit (the local folder is not changed).
     */
    public String[] push(File project, String defaultWorkflow, java.util.Set<String> exclude, Log log) throws IOException, JSONException {
        String base = checkRepo();
        log.line("Repository OK (default branch: " + base + ")");

        List<File> files = new ArrayList<File>();
        FileUtil.walk(project, files);
        if (exclude != null && !exclude.isEmpty()) {
            String r0 = project.getAbsolutePath();
            List<File> kept = new ArrayList<File>();
            for (File f : files) {
                if (!exclude.contains(f.getAbsolutePath().substring(r0.length() + 1).replace(File.separatorChar, '/'))) kept.add(f);
            }
            files = kept;
        }
        if (files.size() > MAX_FILES) throw new IOException("Too many files (" + files.size() + "); limit is " + MAX_FILES);
        long total = 0;
        for (File f : files) total += f.length();
        if (total > MAX_TOTAL_BYTES) throw new IOException("Project is " + FileUtil.humanSize(total) + "; limit is 40 MB");

        JSONArray tree = new JSONArray();
        boolean hasWorkflow = false;
        int i = 0;
        String root = project.getAbsolutePath();
        for (File f : files) {
            if (log.cancelled()) throw new IOException("Cancelled");
            String rel = f.getAbsolutePath().substring(root.length() + 1).replace(File.separatorChar, '/');
            if (rel.startsWith(".github/workflows/") && (rel.endsWith(".yml") || rel.endsWith(".yaml"))) hasWorkflow = true;
            byte[] data = FileUtil.readBytes(f);
            JSONObject e = new JSONObject();
            e.put("path", rel);
            e.put("mode", f.getName().equals("gradlew") ? "100755" : "100644");
            e.put("type", "blob");
            if (isText(f, data)) {
                e.put("content", new String(data, FileUtil.UTF8));
            } else {
                JSONObject b = new JSONObject();
                b.put("content", Base64.encodeToString(data, Base64.NO_WRAP));
                b.put("encoding", "base64");
                e.put("sha", call("POST", repoUrl("/git/blobs"), b).getString("sha"));
            }
            tree.put(e);
            i++;
            if (i % 10 == 0 || i == files.size()) log.line("Uploaded " + i + "/" + files.size() + " files");
        }
        if (!hasWorkflow) {
            JSONObject e = new JSONObject();
            e.put("path", ".github/workflows/build.yml");
            e.put("mode", "100644");
            e.put("type", "blob");
            e.put("content", defaultWorkflow);
            tree.put(e);
            log.line("No workflow in project: adding the default build workflow to the commit");
        }

        JSONObject tb = new JSONObject();
        tb.put("tree", tree);
        String treeSha = call("POST", repoUrl("/git/trees"), tb).getString("sha");

        String parent = null;
        try {
            parent = call("GET", repoUrl("/git/ref/heads/" + base), null).getJSONObject("object").getString("sha");
        } catch (IOException ignored) {
            // no parent: the commit becomes a root commit
        }
        JSONObject cb = new JSONObject();
        cb.put("message", "Cloud build from Android Builder Pro: " + project.getName());
        cb.put("tree", treeSha);
        JSONArray parents = new JSONArray();
        if (parent != null) parents.put(parent);
        cb.put("parents", parents);
        String commit = call("POST", repoUrl("/git/commits"), cb).getString("sha");

        String branch = "abp-build-" + (System.currentTimeMillis() / 1000);
        JSONObject rb = new JSONObject();
        rb.put("ref", "refs/heads/" + branch);
        rb.put("sha", commit);
        call("POST", repoUrl("/git/refs"), rb);
        log.line("Pushed commit " + commit.substring(0, 7) + " to branch " + branch);
        return new String[]{commit, branch};
    }

    // ---------------------------------------------------------------- actions

    /** Finds the workflow run for a commit, or null if none exists (yet). */
    public Run findRun(String sha) throws IOException, JSONException {
        JSONArray runs = call("GET", repoUrl("/actions/runs?head_sha=" + sha + "&per_page=5"), null).optJSONArray("workflow_runs");
        if (runs == null || runs.length() == 0) return null;
        return parseRun(runs.getJSONObject(0));
    }

    public Run getRun(long id) throws IOException, JSONException {
        return parseRun(call("GET", repoUrl("/actions/runs/" + id), null));
    }

    private static Run parseRun(JSONObject o) {
        Run r = new Run();
        r.id = o.optLong("id");
        r.status = o.optString("status", "");
        r.conclusion = o.isNull("conclusion") ? "" : o.optString("conclusion", "");
        r.url = o.optString("html_url", "");
        return r;
    }

    /** Name of the first failed step, e.g. "Build debug APK", or "" if unknown. */
    public String failedStep(long runId) {
        try {
            JSONArray jobs = call("GET", repoUrl("/actions/runs/" + runId + "/jobs"), null).optJSONArray("jobs");
            if (jobs == null) return "";
            for (int i = 0; i < jobs.length(); i++) {
                JSONArray steps = jobs.getJSONObject(i).optJSONArray("steps");
                if (steps == null) continue;
                for (int s = 0; s < steps.length(); s++) {
                    JSONObject st = steps.getJSONObject(s);
                    if ("failure".equals(st.optString("conclusion"))) return st.optString("name", "");
                }
            }
        } catch (Exception ignored) {
            // best effort only
        }
        return "";
    }

    /** Downloads the run's first artifact (a ZIP) to dest. Returns its name. */
    public String downloadArtifact(long runId, File dest) throws IOException, JSONException {
        JSONArray arts = call("GET", repoUrl("/actions/runs/" + runId + "/artifacts"), null).optJSONArray("artifacts");
        if (arts == null || arts.length() == 0) throw new IOException("The run produced no artifact");
        JSONObject a = arts.getJSONObject(0);
        Net.download(repoUrl("/actions/artifacts/" + a.getLong("id") + "/zip"), headers(), dest, 200L * 1024 * 1024);
        return a.optString("name", "artifact");
    }

    public void deleteBranch(String branch) {
        try {
            Net.request("DELETE", repoUrl("/git/refs/heads/" + branch), headers(), null, 20000);
        } catch (IOException ignored) {
            // leaving the branch behind is harmless
        }
    }
}
