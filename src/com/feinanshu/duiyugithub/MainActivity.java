package com.feinanshu.duiyugithub;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;

public class MainActivity extends Activity {

    private static final int C_BG = 0xFFFCFDFF;
    private static final int C_BAR = 0xFFE8F5FC;
    private static final int C_LINE = 0xFFA4C1D7;
    private static final int C_TXT2 = 0xFF3A526C;
    private static final int C_TXT = 0xFF122337;
    private static final int C_ACCENT = 0xFF4691DC;
    private static final int C_ACCENT_D = 0xFF1B64BF;
    private static final int C_CARD = 0xFFFFFFFF;
    private static final int C_WARN = 0xFFB3261E;
    private static final int C_OK = 0xFF2E7D32;

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final int REQ_DIR = 3001;
    private static final int REQ_SAVE = 3002;

    private static final int MODE_REPOS = 0;
    private static final int MODE_STAR = 1;
    private static final int MODE_NOTIFY = 2;
    private static final int MODE_ME = 3;

    private GhApi api;
    private GhStore store;

    private LinearLayout root;
    private LinearLayout topBar;
    private FrameLayout content;
    private LinearLayout bottomBar;
    private TextView titleView;
    private TextView backView;
    private TextView actionView;
    private TextView[] tabViews = new TextView[4];

    private final ArrayList<Runnable> history = new ArrayList<Runnable>();
    private Runnable currentPage = null;

    private LinearLayout listBox;
    private int pageNum = 1;
    private boolean hasMore = false;
    private String curQuery = "";
    private int homeMode = MODE_REPOS;

    private String owner = "";
    private String repo = "";
    private String branch = "";
    private String path = "";
    private JSONArray tree = null;
    private JSONObject repoInfo = null;
    private LinearLayout fileBox = null;
    private TextView crumbView = null;

    private String filePath = "";
    private String fileSha = "";
    private String fileText = "";
    private int fileSize = 0;
    private boolean fileIsText = true;

    private int issueNumber = 0;
    private Uri pendingSaveUri = null;
    private ProgressDialog pd = null;

    private String pendingCommitMsg = "从堆域 Github 上传文件夹";
    private int fileSaveMode = 0;

    private static final class FEntry {
        String path;
        Uri uri;
        long size;

        FEntry(String p, Uri u, long s) {
            path = p;
            uri = u;
            size = s;
        }
    }

    private interface OnText {
        void on(String s);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);

        store = new GhStore(this);
        api = new GhApi();
        api.setApiBase(store.apiBase());
        api.setToken(store.token());

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(C_ACCENT_D);
            getWindow().setNavigationBarColor(C_BAR);
        }

        buildUi();

        if (api.getToken().length() == 0) {
            showLogin();
        } else {
            loadUser(true);
        }
    }

    // ================= 基础 UI =================

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }

    private GradientDrawable bg(int color, int radiusDp, int strokeDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        if (radiusDp > 0) {
            g.setCornerRadius(dp(radiusDp));
        }
        if (strokeDp > 0) {
            g.setStroke(dp(strokeDp), strokeColor);
        }
        return g;
    }

    private TextView textBtn(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setTypeface(Typeface.SANS_SERIF, Typeface.NORMAL);
        return t;
    }

    private LinearLayout card() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackgroundDrawable(bg(C_CARD, 2, 1, C_LINE));
        v.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.leftMargin = dp(8);
        lp.rightMargin = dp(8);
        lp.topMargin = dp(5);
        lp.bottomMargin = dp(5);
        v.setLayoutParams(lp);
        v.setClickable(true);
        return v;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(C_BAR);
        topBar.setPadding(dp(2), 0, dp(2), 0);

        backView = textBtn("←", 22, C_TXT);
        topBar.addView(backView, new LinearLayout.LayoutParams(dp(44), dp(50)));

        titleView = new TextView(this);
        titleView.setTextSize(16);
        titleView.setTextColor(C_TXT);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        titleView.setPadding(dp(4), 0, dp(4), 0);
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, dp(50), 1));

        actionView = textBtn("", 13, C_ACCENT_D);
        actionView.setPadding(dp(10), 0, dp(10), 0);
        topBar.addView(actionView, new LinearLayout.LayoutParams(WRAP, dp(50)));

        root.addView(topBar, new LinearLayout.LayoutParams(MATCH, dp(50)));

        View divider = new View(this);
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{C_ACCENT, C_ACCENT_D});
        divider.setBackgroundDrawable(gd);
        root.addView(divider, new LinearLayout.LayoutParams(MATCH, dp(2)));

        ProgressBar thin = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        thin.setVisibility(View.GONE);
        root.addView(thin, new LinearLayout.LayoutParams(MATCH, 0));

        content = new FrameLayout(this);
        content.setBackgroundColor(C_BG);
        root.addView(content, new LinearLayout.LayoutParams(MATCH, 0, 1));

        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setBackgroundColor(C_BAR);
        bottomBar.setPadding(dp(2), 0, dp(2), 0);
        bottomBar.setVisibility(View.GONE);

        String[] tabs = new String[]{"仓库", "星标", "通知", "我"};
        for (int i = 0; i < tabs.length; i++) {
            final int mode = i;
            TextView t = textBtn(tabs[i], 12, C_TXT2);
            t.setTypeface(Typeface.SANS_SERIF, Typeface.NORMAL);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    switchTab(mode);
                }
            });
            tabViews[i] = t;
            bottomBar.addView(t, new LinearLayout.LayoutParams(0, dp(48), 1));
        }

        root.addView(bottomBar, new LinearLayout.LayoutParams(MATCH, dp(48)));

        setContentView(root);

        backView.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                goBack();
            }
        });
    }

    private void setHeader(String title, boolean showBack, String action, View.OnClickListener click) {
        titleView.setText(title);
        backView.setVisibility(showBack ? View.VISIBLE : View.GONE);
        if (action == null || action.length() == 0) {
            actionView.setVisibility(View.GONE);
            actionView.setOnClickListener(null);
        } else {
            actionView.setVisibility(View.VISIBLE);
            actionView.setText(action);
            actionView.setOnClickListener(click);
        }
    }

    private void setTabSel(int mode) {
        for (int i = 0; i < 4; i++) {
            boolean on = i == mode;
            tabViews[i].setTextColor(on ? C_ACCENT_D : C_TXT2);
            tabViews[i].setTypeface(Typeface.SANS_SERIF, on ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private void openPage(Runnable page) {
        if (currentPage != null) {
            history.add(currentPage);
        }
        currentPage = page;
        page.run();
    }

    private void goBack() {
        if (history.size() > 0) {
            Runnable r = history.remove(history.size() - 1);
            currentPage = r;
            r.run();
        } else if (homeMode != MODE_REPOS) {
            switchTab(MODE_REPOS);
        } else {
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        goBack();
    }

    private ScrollView pageScroll() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(C_BG);
        sv.setFillViewport(true);
        return sv;
    }

    private LinearLayout pageColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(4), dp(8), dp(4), dp(18));
        return col;
    }

    private void showPage(View v) {
        content.removeAllViews();
        content.addView(v, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    // ================= 登录 =================

    private void showLogin() {
        bottomBar.setVisibility(View.GONE);
        setHeader("堆域 Github", false, null, null);

        ScrollView sv = pageScroll();
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(26), dp(18), dp(18));

        TextView logo = label("堆域 Github", 26, C_ACCENT_D, true);
        logo.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(logo, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView sub = label("一个只干 Git 的客户端", 13, C_TXT2, false);
        sub.setGravity(Gravity.CENTER_HORIZONTAL);
        sub.setPadding(0, dp(6), 0, dp(22));
        col.addView(sub, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout box = card();
        box.setLayoutParams(new LinearLayout.LayoutParams(MATCH, WRAP));

        box.addView(label("访问令牌（PAT）", 14, C_TXT, true), new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView tip = label("在 GitHub 网页端 设置 → 开发者设置 → 个人访问令牌 里生成，勾选 repo 权限即可。令牌只保存在本机。", 12, C_TXT2, false);
        tip.setPadding(0, dp(6), 0, dp(10));
        box.addView(tip, new LinearLayout.LayoutParams(MATCH, WRAP));

        final EditText et = new EditText(this);
        et.setHint("ghp_ 或 github_pat_ 开头");
        et.setTextSize(13);
        et.setTextColor(C_TXT);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        et.setBackgroundDrawable(bg(C_BG, 2, 1, C_LINE));
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        box.addView(et, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView go = textBtn("登录", 14, 0xFFFFFFFF);
        go.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        go.setBackgroundDrawable(bg(C_ACCENT_D, 2, 0, 0));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(MATCH, dp(44));
        glp.topMargin = dp(12);
        box.addView(go, glp);

        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String t = et.getText().toString().trim();
                if (t.length() < 10) {
                    toast("令牌太短，检查一下");
                    return;
                }
                api.setToken(t);
                store.setToken(t);
                loadUser(true);
            }
        });

        TextView help = textBtn("怎么生成令牌？", 12, C_ACCENT_D);
        help.setPadding(0, dp(12), 0, 0);
        help.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openUrl("https://github.com/settings/tokens/new?scopes=repo&description=DuiyuGithub");
            }
        });
        box.addView(help, new LinearLayout.LayoutParams(MATCH, WRAP));

        col.addView(box, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView foot = label("提示：手机上直接装 APK 就能用，不依赖谷歌服务。", 11, C_TXT2, false);
        foot.setPadding(dp(4), dp(16), dp(4), 0);
        col.addView(foot, new LinearLayout.LayoutParams(MATCH, WRAP));

        sv.addView(col, new LinearLayout.LayoutParams(MATCH, WRAP));
        showPage(sv);
    }

    private void loadUser(final boolean thenHome) {
        showBusy("正在校验令牌…");
        api.get("/user", new GhApi.Cb() {
            public void ok(String body) {
                hideBusy();
                try {
                    JSONObject o = new JSONObject(body);
                    String login = o.optString("login", "");
                    String name = o.optString("name", "");
                    String avatar = o.optString("avatar_url", "");
                    store.setUser(login, name, avatar);
                } catch (Exception e) {
                    toast("返回数据解析失败");
                }
                if (thenHome) {
                    switchTab(MODE_REPOS);
                }
            }

            public void fail(int code, String msg) {
                hideBusy();
                if (code == 401) {
                    store.clearLogin();
                    api.setToken("");
                    toast("令牌无效，请重新填");
                    showLogin();
                } else {
                    toast("校验失败：" + msg);
                }
            }
        });
    }

    // ================= 主页 / 列表 =================

    private void switchTab(int mode) {
        history.clear();
        currentPage = null;
        homeMode = mode;
        setTabSel(mode);
        bottomBar.setVisibility(View.VISIBLE);
        final Runnable page = new Runnable() {
            public void run() {
                renderHome();
            }
        };
        currentPage = page;
        page.run();
    }

    private void renderHome() {
        bottomBar.setVisibility(View.VISIBLE);
        setTabSel(homeMode);
        listBox = null;
        pageNum = 1;
        hasMore = true;
        curQuery = "";

        ScrollView sv = pageScroll();
        final LinearLayout col = pageColumn();
        listBox = col;
        sv.addView(col, new LinearLayout.LayoutParams(MATCH, WRAP));
        showPage(sv);

        if (homeMode == MODE_REPOS) {
            setHeader("堆域 Github", false, "＋", new View.OnClickListener() {
                public void onClick(View v) {
                    newRepoDialog();
                }
            });
            loadReposPage(true);
        } else if (homeMode == MODE_STAR) {
            setHeader("我的星标", false, "搜索", new View.OnClickListener() {
                public void onClick(View v) {
                    searchDialog();
                }
            });
            loadStarredPage(true);
        } else if (homeMode == MODE_NOTIFY) {
            setHeader("通知", false, "刷新", new View.OnClickListener() {
                public void onClick(View v) {
                    renderHome();
                }
            });
            loadNotify();
        } else {
            setHeader("我的", false, "设置", new View.OnClickListener() {
                public void onClick(View v) {
                    accountDialog();
                }
            });
            renderMe();
        }
    }

    private LinearLayout emptyHint(String s) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(46), dp(16), dp(46));
        TextView t = label(s, 13, C_TXT2, false);
        t.setGravity(Gravity.CENTER);
        box.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
        return box;
    }

    private void loadReposPage(final boolean reset) {
        if (listBox == null) {
            return;
        }
        if (reset) {
            listBox.removeAllViews();
            pageNum = 1;
            hasMore = true;
        }
        listBox.addView(emptyHint("正在读取仓库…"), new LinearLayout.LayoutParams(MATCH, WRAP));
        String p = "/user/repos?sort=updated&per_page=30&page=" + pageNum + "&affiliation=owner,collaborator,organization_member";
        api.get(p, new GhApi.Cb() {
            public void ok(String body) {
                if (listBox == null) {
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(body);
                    listBox.removeAllViews();
                    if (arr.length() == 0) {
                        hasMore = false;
                        if (pageNum == 1) {
                            listBox.addView(emptyHint("还没有仓库，点右上角 ＋ 建一个"), new LinearLayout.LayoutParams(MATCH, WRAP));
                        }
                        return;
                    }
                    for (int i = 0; i < arr.length(); i++) {
                        addRepoCard(arr.optJSONObject(i));
                    }
                    pageNum++;
                    afterListLoad(arr.length());
                } catch (Exception e) {
                    toast("列表解析失败");
                }
            }

            public void fail(int code, String msg) {
                toast("仓库列表失败：" + msg);
            }
        });
    }

    private void loadStarredPage(final boolean reset) {
        if (listBox == null) {
            return;
        }
        if (reset) {
            listBox.removeAllViews();
            pageNum = 1;
            hasMore = true;
        }
        listBox.addView(emptyHint("正在读取星标…"), new LinearLayout.LayoutParams(MATCH, WRAP));
        api.get("/user/starred?per_page=30&page=" + pageNum, new GhApi.Cb() {
            public void ok(String body) {
                if (listBox == null) {
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(body);
                    listBox.removeAllViews();
                    if (arr.length() == 0) {
                        hasMore = false;
                        if (pageNum == 1) {
                            listBox.addView(emptyHint("还没有标星仓库"), new LinearLayout.LayoutParams(MATCH, WRAP));
                        }
                        return;
                    }
                    for (int i = 0; i < arr.length(); i++) {
                        addRepoCard(arr.optJSONObject(i));
                    }
                    pageNum++;
                    afterListLoad(arr.length());
                } catch (Exception e) {
                    toast("列表解析失败");
                }
            }

            public void fail(int code, String msg) {
                toast("星标列表失败：" + msg);
            }
        });
    }

    private void afterListLoad(int got) {
        if (listBox == null) {
            return;
        }
        if (got > 0 && hasMore) {
            TextView more = textBtn("加载更多", 13, C_ACCENT_D);
            more.setBackgroundDrawable(bg(C_BG, 2, 1, C_LINE));
            more.setPadding(0, dp(12), 0, dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
            lp.leftMargin = dp(8);
            lp.rightMargin = dp(8);
            lp.topMargin = dp(8);
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (homeMode == MODE_REPOS) {
                        loadReposPage(false);
                    } else {
                        loadStarredPage(false);
                    }
                }
            });
            listBox.addView(more, lp);
        }
    }

    private void addRepoCard(JSONObject o) {
        if (o == null || listBox == null) {
            return;
        }
        String full = o.optString("full_name", "");
        final String oo = ownerOf(full);
        final String rr = nameOf(full);

        LinearLayout c = card();

        LinearLayout line1 = new LinearLayout(this);
        line1.setOrientation(LinearLayout.HORIZONTAL);
        line1.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = label(rr, 15, C_TXT, true);
        line1.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));

        boolean priv = o.optBoolean("private", false);
        TextView tag = label(priv ? "私有" : "公开", 10, priv ? C_WARN : C_OK, false);
        tag.setBackgroundDrawable(bg(priv ? 0xFFFFF1F0 : 0xFFEAF7EC, 2, 1, priv ? 0xFFE8B4AE : 0xFFB2D8B6));
        tag.setPadding(dp(6), dp(2), dp(6), dp(2));
        line1.addView(tag, new LinearLayout.LayoutParams(WRAP, WRAP));

        c.addView(line1, new LinearLayout.LayoutParams(MATCH, WRAP));

        String desc = o.optString("description", "");
        if (desc.length() > 0 && !"null".equals(desc)) {
            TextView d = label(desc, 12, C_TXT2, false);
            d.setMaxLines(2);
            d.setEllipsize(TextUtils.TruncateAt.END);
            d.setPadding(0, dp(4), 0, dp(2));
            c.addView(d, new LinearLayout.LayoutParams(MATCH, WRAP));
        }

        String meta = oo + "  ★ " + o.optInt("stargazers_count", 0);
        String lang = o.optString("language", "");
        if (lang.length() > 0 && !"null".equals(lang)) {
            meta = meta + "  ·  " + lang;
        }
        String up = o.optString("updated_at", "");
        if (up.length() >= 10) {
            meta = meta + "  ·  " + up.substring(0, 10);
        }
        TextView m = label(meta, 11, C_TXT2, false);
        m.setPadding(0, dp(4), 0, 0);
        c.addView(m, new LinearLayout.LayoutParams(MATCH, WRAP));

        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openRepo(oo, rr);
            }
        });

        listBox.addView(c);
    }

    private String ownerOf(String full) {
        int i = full.indexOf('/');
        return i > 0 ? full.substring(0, i) : store.login();
    }

    private String nameOf(String full) {
        int i = full.indexOf('/');
        return i > 0 ? full.substring(i + 1) : full;
    }

    private void searchDialog() {
        askOneLine("搜索仓库", "仓库名 / 关键词 / user:xxx", "", new OnText() {
            public void on(String s) {
                if (s.trim().length() == 0) {
                    return;
                }
                curQuery = s.trim();
                openPage(new Runnable() {
                    public void run() {
                        renderSearch();
                    }
                });
            }
        });
    }

    private void renderSearch() {
        bottomBar.setVisibility(View.VISIBLE);
        setTabSel(MODE_STAR);
        setHeader("搜索：" + curQuery, true, null, null);

        ScrollView sv = pageScroll();
        LinearLayout col = pageColumn();
        listBox = col;
        sv.addView(col, new LinearLayout.LayoutParams(MATCH, WRAP));
        showPage(sv);

        listBox.addView(emptyHint("正在搜索…"), new LinearLayout.LayoutParams(MATCH, WRAP));

        String q = Uri.encode(curQuery);
        api.get("/search/repositories?q=" + q + "&per_page=30", new GhApi.Cb() {
            public void ok(String body) {
                if (listBox == null) {
                    return;
                }
                listBox.removeAllViews();
                try {
                    JSONObject o = new JSONObject(body);
                    JSONArray arr = o.optJSONArray("items");
                    if (arr == null || arr.length() == 0) {
                        listBox.addView(emptyHint("没搜到结果"), new LinearLayout.LayoutParams(MATCH, WRAP));
                        return;
                    }
                    for (int i = 0; i < arr.length(); i++) {
                        addRepoCard(arr.optJSONObject(i));
                    }
                } catch (Exception e) {
                    toast("搜索解析失败");
                }
            }

            public void fail(int code, String msg) {
                toast("搜索失败：" + msg);
            }
        });
    }

    private void renderMe() {
        if (listBox == null) {
            return;
        }
        listBox.removeAllViews();

        LinearLayout c = card();
        TextView name = label(store.userName().length() > 0 ? store.userName() : store.login(), 18, C_TXT, true);
        c.addView(name, new LinearLayout.LayoutParams(MATCH, WRAP));
        TextView login = label("@" + store.login(), 12, C_TXT2, false);
        login.setPadding(0, dp(2), 0, dp(8));
        c.addView(login, new LinearLayout.LayoutParams(MATCH, WRAP));

        String base = api.apiBase();
        TextView info = label("接口：" + base + "\n令牌：本机保存 · 不上传", 11, C_TXT2, false);
        c.addView(info, new LinearLayout.LayoutParams(MATCH, WRAP));
        listBox.addView(c);

        LinearLayout op = card();
        op.addView(label("账号", 14, C_TXT, true), new LinearLayout.LayoutParams(MATCH, WRAP));

        String[] items = new String[]{"切换账号 / 重新登录", "修改接口地址（企业版 GitHub）", "查看令牌生成页", "关于堆域 Github"};
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            TextView t = label(items[i], 13, C_TXT2, false);
            t.setPadding(0, dp(13), 0, dp(13));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    meAction(which);
                }
            });
            op.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        listBox.addView(op);
    }

    private void meAction(int which) {
        if (which == 0) {
            store.clearLogin();
            api.setToken("");
            history.clear();
            currentPage = null;
            showLogin();
        } else if (which == 1) {
            askOneLine("接口地址", "https://api.github.com", api.apiBase(), new OnText() {
                public void on(String s) {
                    store.setApiBase(s.trim());
                    api.setApiBase(s.trim());
                    toast("已切换到 " + api.apiBase());
                    renderMe();
                }
            });
        } else if (which == 2) {
            openUrl("https://github.com/settings/tokens");
        } else {
            showAbout();
        }
    }

    private void accountDialog() {
        String[] items = new String[]{"刷新账号信息", "切换账号 / 重新登录", "关于"};
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("设置")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        if (which == 0) {
                            loadUser(false);
                        } else if (which == 1) {
                            meAction(0);
                        } else {
                            showAbout();
                        }
                    }
                }).create();
        d.show();
    }

    private void showAbout() {
        String msg = "堆域 Github 1.0.0\n\n"
                + "只做一件事：在手机上干净地存取 GitHub 仓库。\n\n"
                + "· 浏览仓库、切换分支、看提交历史\n"
                + "· 新建仓库、新建/编辑/删除文件\n"
                + "· 把一个本地文件夹整批提交上去\n"
                + "· 下载仓库 zip、下载单个文件\n"
                + "· Issues 查看与评论\n\n"
                + "不依赖谷歌服务，不收集任何数据，令牌只存本机。";
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("关于")
                .setMessage(msg)
                .setPositiveButton("知道了", null)
                .create();
        d.show();
    }

    // ================= 通知 =================

    private void loadNotify() {
        if (listBox == null) {
            return;
        }
        listBox.removeAllViews();
        listBox.addView(emptyHint("正在拉取通知…"), new LinearLayout.LayoutParams(MATCH, WRAP));

        api.get("/notifications?all=false&per_page=30", new GhApi.Cb() {
            public void ok(String body) {
                if (listBox == null) {
                    return;
                }
                listBox.removeAllViews();
                try {
                    JSONArray arr = new JSONArray(body);
                    if (arr.length() == 0) {
                        listBox.addView(emptyHint("没有未读通知"), new LinearLayout.LayoutParams(MATCH, WRAP));
                        return;
                    }
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) {
                            continue;
                        }
                        LinearLayout c = card();
                        JSONObject sub = o.optJSONObject("subject");
                        String title = sub == null ? "" : sub.optString("title", "");
                        String type = sub == null ? "" : sub.optString("type", "");
                        JSONObject rp = o.optJSONObject("repository");
                        String full = rp == null ? "" : rp.optString("full_name", "");

                        c.addView(label(title, 14, C_TXT, true), new LinearLayout.LayoutParams(MATCH, WRAP));
                        TextView m = label(full + "  ·  " + type, 11, C_TXT2, false);
                        m.setPadding(0, dp(4), 0, 0);
                        c.addView(m, new LinearLayout.LayoutParams(MATCH, WRAP));

                        final String fo = ownerOf(full);
                        final String fr = nameOf(full);
                        c.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                openRepo(fo, fr);
                            }
                        });
                        listBox.addView(c);
                    }
                } catch (Exception e) {
                    toast("通知解析失败");
                }
            }

            public void fail(int code, String msg) {
                toast("通知失败：" + msg);
            }
        });
    }

    // ================= 仓库页 =================

    private void openRepo(final String o, final String r) {
        final Runnable page = new Runnable() {
            public void run() {
                owner = o;
                repo = r;
                branch = "";
                path = "";
                tree = null;
                repoInfo = null;
                renderRepo();
            }
        };
        openPage(page);
    }

    private void renderRepo() {
        bottomBar.setVisibility(View.GONE);
        setHeader(owner + "/" + repo, true, "⋯", new View.OnClickListener() {
            public void onClick(View v) {
                repoMenu();
            }
        });

        ScrollView sv = pageScroll();
        LinearLayout col = pageColumn();
        sv.addView(col, new LinearLayout.LayoutParams(MATCH, WRAP));
        showPage(sv);

        LinearLayout head = card();
        TextView nm = label(repo, 17, C_TXT, true);
        head.addView(nm, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView own = label(owner, 12, C_TXT2, false);
        own.setPadding(0, dp(2), 0, dp(6));
        head.addView(own, new LinearLayout.LayoutParams(MATCH, WRAP));

        final TextView desc = label("正在读取仓库信息…", 12, C_TXT2, false);
        head.addView(desc, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.setPadding(0, dp(10), 0, 0);

        TextView b1 = chip("分支");
        ops.addView(b1, chipLp());
        TextView b2 = chip("★ 标星");
        ops.addView(b2, chipLp());
        TextView b3 = chip("下载");
        ops.addView(b3, chipLp());
        TextView b4 = chip("上传");
        ops.addView(b4, chipLp());

        head.addView(ops, new LinearLayout.LayoutParams(MATCH, WRAP));

        col.addView(head);

        crumbView = label("/", 12, C_ACCENT_D, false);
        crumbView.setPadding(dp(14), dp(6), dp(14), dp(2));
        crumbView.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (path.length() > 0) {
                    int i = path.lastIndexOf('/', path.length() - 2);
                    path = i >= 0 ? path.substring(0, i + 1) : "";
                    renderTree();
                }
            }
        });
        col.addView(crumbView, new LinearLayout.LayoutParams(MATCH, WRAP));

        fileBox = new LinearLayout(this);
        fileBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(fileBox, new LinearLayout.LayoutParams(MATCH, WRAP));

        b1.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                branchDialog();
            }
        });
        b2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                starToggle();
            }
        });
        b3.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                downloadZipFlow();
            }
        });
        b4.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                uploadDirFlow();
            }
        });

        api.get("/repos/" + owner + "/" + repo, new GhApi.Cb() {
            public void ok(String body) {
                try {
                    repoInfo = new JSONObject(body);
                    String d = repoInfo.optString("description", "");
                    desc.setText(d.length() == 0 || "null".equals(d) ? "（没有简介）" : d);
                    if (branch.length() == 0) {
                        branch = repoInfo.optString("default_branch", "main");
                    }
                    loadTree();
                } catch (Exception e) {
                    toast("仓库信息解析失败");
                }
            }

            public void fail(int code, String msg) {
                desc.setText("读取失败：" + msg);
            }
        });
    }

    private TextView chip(String s) {
        TextView t = textBtn(s, 12, C_ACCENT_D);
        t.setBackgroundDrawable(bg(C_BAR, 2, 1, C_LINE));
        return t;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1);
        lp.rightMargin = dp(5);
        lp.leftMargin = dp(2);
        return lp;
    }

    private void loadTree() {
        if (fileBox == null) {
            return;
        }
        fileBox.removeAllViews();
        fileBox.addView(emptyHint("正在读取文件树…"), new LinearLayout.LayoutParams(MATCH, WRAP));

        showBusy("读取分支 " + branch);
        api.get("/repos/" + owner + "/" + repo + "/git/trees/" + Uri.encode(branch) + "?recursive=1", new GhApi.Cb() {
            public void ok(String body) {
                hideBusy();
                try {
                    JSONObject o = new JSONObject(body);
                    tree = o.optJSONArray("tree");
                    if (o.optBoolean("truncated", false)) {
                        toast("仓库太大，文件树被截断，只显示了一部分");
                    }
                } catch (Exception e) {
                    tree = null;
                }
                path = "";
                renderTree();
            }

            public void fail(int code, String msg) {
                hideBusy();
                if (fileBox != null) {
                    fileBox.removeAllViews();
                    fileBox.addView(emptyHint("读取文件树失败：" + msg), new LinearLayout.LayoutParams(MATCH, WRAP));
                }
            }
        });
    }

    private void renderTree() {
        if (fileBox == null) {
            return;
        }
        fileBox.removeAllViews();
        if (crumbView != null) {
            crumbView.setText("/" + path);
        }
        if (tree == null) {
            fileBox.addView(emptyHint("没有文件"), new LinearLayout.LayoutParams(MATCH, WRAP));
            return;
        }

        HashSet<String> dirs = new HashSet<String>();
        ArrayList<String> fileNames = new ArrayList<String>();

        for (int i = 0; i < tree.length(); i++) {
            JSONObject e = tree.optJSONObject(i);
            if (e == null) {
                continue;
            }
            if (!"blob".equals(e.optString("type", ""))) {
                continue;
            }
            String p = e.optString("path", "");
            if (!p.startsWith(path)) {
                continue;
            }
            String rest = p.substring(path.length());
            if (rest.length() == 0) {
                continue;
            }
            int slash = rest.indexOf('/');
            if (slash > 0) {
                dirs.add(rest.substring(0, slash));
            } else {
                fileNames.add(rest);
            }
        }

        if (dirs.size() == 0 && fileNames.size() == 0) {
            fileBox.addView(emptyHint("这个目录是空的"), new LinearLayout.LayoutParams(MATCH, WRAP));
            return;
        }

        java.util.Iterator<String> it = dirs.iterator();
        while (it.hasNext()) {
            final String d = it.next();
            LinearLayout c = card();
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);

            TextView ic = label("▸", 15, C_ACCENT_D, false);
            line.addView(ic, new LinearLayout.LayoutParams(dp(24), WRAP));

            TextView nm = label(d, 14, C_TXT, true);
            line.addView(nm, new LinearLayout.LayoutParams(0, WRAP, 1));

            c.addView(line, new LinearLayout.LayoutParams(MATCH, WRAP));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    path = path + d + "/";
                    renderTree();
                }
            });
            fileBox.addView(c);
        }

        for (int i = 0; i < fileNames.size(); i++) {
            final String f = fileNames.get(i);
            LinearLayout c = card();
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);

            TextView ic = label("▤", 14, C_TXT2, false);
            line.addView(ic, new LinearLayout.LayoutParams(dp(24), WRAP));

            TextView nm = label(f, 14, C_TXT, false);
            line.addView(nm, new LinearLayout.LayoutParams(0, WRAP, 1));

            c.addView(line, new LinearLayout.LayoutParams(MATCH, WRAP));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    openFile(path + f);
                }
            });
            fileBox.addView(c);
        }

        TextView tip = label("共 " + (dirs.size() + fileNames.size()) + " 项", 11, C_TXT2, false);
        tip.setPadding(dp(10), dp(8), dp(10), dp(4));
        fileBox.addView(tip, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    private void repoMenu() {
        String[] items = new String[]{
                "切换分支",
                "标星 / 取消标星",
                "下载整个仓库 zip",
                "上传本地文件夹到当前分支",
                "新建文件",
                "查看提交历史",
                "查看 Issues",
                "复制仓库地址",
                "在浏览器打开",
                "刷新"
        };
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(owner + "/" + repo)
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        if (which == 0) {
                            branchDialog();
                        } else if (which == 1) {
                            starToggle();
                        } else if (which == 2) {
                            downloadZipFlow();
                        } else if (which == 3) {
                            uploadDirFlow();
                        } else if (which == 4) {
                            newFileDialog();
                        } else if (which == 5) {
                            openPage(new Runnable() {
                                public void run() {
                                    renderCommits();
                                }
                            });
                        } else if (which == 6) {
                            openPage(new Runnable() {
                                public void run() {
                                    renderIssues();
                                }
                            });
                        } else if (which == 7) {
                            copyText("https://github.com/" + owner + "/" + repo + ".git");
                            toast("已复制 clone 地址");
                        } else if (which == 8) {
                            openUrl("https://github.com/" + owner + "/" + repo);
                        } else {
                            renderRepo();
                        }
                    }
                }).create();
        d.show();
    }

    private void branchDialog() {
        showBusy("读取分支…");
        api.get("/repos/" + owner + "/" + repo + "/branches?per_page=100", new GhApi.Cb() {
            public void ok(String body) {
                hideBusy();
                try {
                    JSONArray arr = new JSONArray(body);
                    final String[] names = new String[arr.length()];
                    for (int i = 0; i < arr.length(); i++) {
                        names[i] = arr.optJSONObject(i).optString("name", "");
                    }
                    int cur = -1;
                    for (int i = 0; i < names.length; i++) {
                        if (names[i].equals(branch)) {
                            cur = i;
                        }
                    }
                    AlertDialog d = new AlertDialog.Builder(MainActivity.this)
                            .setTitle("选择分支")
                            .setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface dlg, int which) {
                                    branch = names[which];
                                    path = "";
                                    dlg.dismiss();
                                    loadTree();
                                }
                            })
                            .setNegativeButton("取消", null)
                            .create();
                    d.show();
                } catch (Exception e) {
                    toast("分支解析失败");
                }
            }

            public void fail(int code, String msg) {
                hideBusy();
                toast("读取分支失败：" + msg);
            }
        });
    }

    private void starToggle() {
        api.get("/user/starred/" + owner + "/" + repo, new GhApi.Cb() {
            public void ok(String body) {
                api.del("/user/starred/" + owner + "/" + repo, null, new GhApi.Cb() {
                    public void ok(String b) {
                        toast("已取消标星");
                    }

                    public void fail(int c, String m) {
                        toast("取消标星失败：" + m);
                    }
                });
            }

            public void fail(int code, String msg) {
                if (code == 404) {
                    api.put("/user/starred/" + owner + "/" + repo, "{}", new GhApi.Cb() {
                        public void ok(String b) {
                            toast("已标星");
                        }

                        public void fail(int c, String m) {
                            toast("标星失败：" + m);
                        }
                    });
                } else {
                    toast("查询标星失败：" + msg);
                }
            }
        });
    }

    // ================= 文件页 =================

    private void openFile(final String p) {
        final Runnable page = new Runnable() {
            public void run() {
                filePath = p;
                fileText = "";
                fileSha = "";
                fileSize = 0;
                fileIsText = true;
                renderFile();
            }
        };
        openPage(page);
    }

    private String fileName(String p) {
        int i = p.lastIndexOf('/');
        return i >= 0 ? p.substring(i + 1) : p;
    }

    private void renderFile() {
        bottomBar.setVisibility(View.GONE);
        setHeader(fileName(filePath), true, "⋯", new View.OnClickListener() {
            public void onClick(View v) {
                fileMenu();
            }
        });

        ScrollView sv = pageScroll();
        LinearLayout col = pageColumn();
        sv.addView(col, new LinearLayout.LayoutParams(MATCH, WRAP));
        showPage(sv);

        TextView info = label(filePath + "\n分支 " + branch, 11, C_TXT2, false);
        info.setPadding(dp(10), dp(4), dp(10), dp(6));
        col.addView(info, new LinearLayout.LayoutParams(MATCH, WRAP));

        final TextView body = new TextView(this);
        body.setTextSize(12);
        body.setTextColor(C_TXT);
        body.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        body.setText("正在读取…");
        body.setTextIsSelectable(true);
        body.setPadding(dp(12), dp(12), dp(12), dp(12));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setBackgroundDrawable(bg(C_CARD, 2, 1, C_LINE));
        hs.setFillViewport(false);
        hs.addView(body, new FrameLayout.LayoutParams(WRAP, WRAP));
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        hsLp.leftMargin = dp(8);
        hsLp.rightMargin = dp(8);
        col.addView(hs, hsLp);

        api.get("/repos/" + owner + "/" + repo + "/contents/" + encodePath(filePath) + "?ref=" + Uri.encode(branch), new GhApi.Cb() {
            public void ok(String b) {
                try {
                    JSONObject o = new JSONObject(b);
                    fileSize = o.optInt("size", 0);
                    fileSha = o.optString("sha", "");
                    String enc = o.optString("encoding", "");
                    String c = o.optString("content", "");
                    if ("base64".equals(enc) && c.length() > 0) {
                        byte[] data = Base64.decode(c.replace("\n", "").replace("\r", ""), Base64.DEFAULT);
                        fileIsText = looksText(data, fileName(filePath));
                        if (fileIsText) {
                            String s = new String(data, "UTF-8");
                            if (s.length() > 250000) {
                                s = s.substring(0, 250000) + "\n\n……（文件较大，已截断显示）";
                            }
                            fileText = s;
                            body.setText(s);
                        } else {
                            fileText = "";
                            body.setText("（二进制文件，共 " + humanSize(data.length) + "）\n\n菜单里可以下载到本地。");
                        }
                    } else {
                        fileIsText = false;
                        body.setText("（这个文件没有内嵌内容，可能是二进制或过大，请用菜单下载）");
                    }
                } catch (Exception e) {
                    body.setText("解析失败");
                }
            }

            public void fail(int code, String msg) {
                body.setText("读取失败：" + msg);
            }
        });
    }

    private String encodePath(String p) {
        String[] parts = p.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(Uri.encode(parts[i]));
        }
        return sb.toString();
    }

    private boolean looksText(byte[] data, String name) {
        String n = name.toLowerCase();
        String[] ok = new String[]{".java", ".xml", ".md", ".txt", ".json", ".js", ".css", ".html",
                ".py", ".kt", ".gradle", ".yml", ".yaml", ".sh", ".c", ".h", ".cpp", ".jsx", ".ts",
                ".svg", ".ini", ".conf", ".properties", ".gitignore", ".toml", ".rs", ".go", ".php", ".rb"};
        for (int i = 0; i < ok.length; i++) {
            if (n.endsWith(ok[i])) {
                return true;
            }
        }
        int check = Math.min(data.length, 4000);
        for (int i = 0; i < check; i++) {
            if (data[i] == 0) {
                return false;
            }
        }
        return true;
    }

    private void fileMenu() {
        String[] items = new String[]{"编辑并提交", "下载到本地", "删除文件", "复制原始地址"};
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(fileName(filePath))
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        if (which == 0) {
                            editFileDialog();
                        } else if (which == 1) {
                            downloadFileFlow();
                        } else if (which == 2) {
                            deleteFileFlow();
                        } else {
                            copyText("https://github.com/" + owner + "/" + repo + "/blob/" + branch + "/" + filePath);
                            toast("已复制");
                        }
                    }
                }).create();
        d.show();
    }

    private void editFileDialog() {
        if (!fileIsText) {
            toast("二进制文件不要在这里编辑");
            return;
        }
        askMulti("编辑：" + fileName(filePath), fileText, new OnText() {
            public void on(String s) {
                commitFile(filePath, s, "编辑 " + fileName(filePath), fileSha);
            }
        });
    }

    private void newFileDialog() {
        askOneLine("新文件路径", "例如 src/main/New.java", "", new OnText() {
            public void on(String p) {
                final String pth = p.trim();
                if (pth.length() == 0) {
                    return;
                }
                askMulti("新文件内容：" + pth, "", new OnText() {
                    public void on(String s) {
                        commitFile(pth, s, "新建 " + pth, null);
                    }
                });
            }
        });
    }

    private void commitFile(final String p, final String content, final String msg, final String sha) {
        showBusy("正在提交…");
        JSONObject body = new JSONObject();
        try {
            body.put("message", msg);
            body.put("content", b64(content.getBytes("UTF-8")));
            body.put("branch", branch);
            if (sha != null && sha.length() > 0) {
                body.put("sha", sha);
            }
        } catch (Exception ignored) {
        }
        api.put("/repos/" + owner + "/" + repo + "/contents/" + encodePath(p), body.toString(), new GhApi.Cb() {
            public void ok(String b) {
                hideBusy();
                toast("已提交到 " + branch);
                if (p.equals(filePath)) {
                    renderFile();
                } else {
                    loadTree();
                }
            }

            public void fail(int code, String m) {
                hideBusy();
                if (code == 409) {
                    toast("文件已经被别人改过，返回刷新再编辑");
                } else {
                    toast("提交失败：" + m);
                }
            }
        });
    }

    private void deleteFileFlow() {
        if (fileSha.length() == 0) {
            toast("缺少文件版本号，先刷新一下");
            return;
        }
        confirm("删除文件", "确定删除 " + filePath + " ？这会生成一次删除提交。", new Runnable() {
            public void run() {
                showBusy("正在删除…");
                JSONObject body = new JSONObject();
                try {
                    body.put("message", "删除 " + filePath);
                    body.put("sha", fileSha);
                    body.put("branch", branch);
                } catch (Exception ignored) {
                }
                api.del("/repos/" + owner + "/" + repo + "/contents/" + encodePath(filePath), body.toString(), new GhApi.Cb() {
                    public void ok(String b) {
                        hideBusy();
                        toast("已删除");
                        goBack();
                    }

                    public void fail(int code, String m) {
                        hideBusy();
                        toast("删除失败：" + m);
                    }
                });
            }
        });
    }

    // ================= 提交历史 =================

    private void renderCommits() {
        bottomBar.setVisibility(View.GONE);
        setHeader("提交历史", true, null, null);

        ScrollView sv = pageScroll();
        LinearLayout col = pageColumn();
        sv.addView(col, new LinearLayout.LayoutParams(MATCH, WRAP));
        showPage(sv);
        listBox = col;
        col.addView(emptyHint("正在读取…"), new LinearLayout.LayoutParams(MATCH, WRAP));

        api.get("/repos/" + owner + "/" + repo + "/commits?sha=" + Uri.encode(branch) + "&per_page=30", new GhApi.Cb() {
            public void ok(String body) {
                if (listBox == null) {
                    return;
                }
                listBox.removeAllViews();
                try {
                    JSONArray arr = new JSONArray(body);
                    if (arr.length() == 0) {
                        listBox.addView(emptyHint("没有提交"), new LinearLayout.LayoutParams(MATCH, WRAP));
                        return;
                    }
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) {
                            continue;
                        }
                        JSONObject commit = o.optJSONObject("commit");
                        String msg = commit == null ? "" : commit.optString("message", "");
                        int nl = msg.indexOf('\n');
                        if (nl > 0) {
                            msg = msg.substring(0, nl);
                        }
                        String sha = o.optString("sha", "");
                        String author = "";
                        String date = "";
                        if (commit != null) {
                            JSONObject a = commit.optJSONObject("author");
                            if (a != null) {
                                author = a.optString("name", "");
                                String d = a.optString("date", "");
                                if (d.length() >= 10) {
                                    date = d.substring(0, 10);
                                }
                            }
                        }

                        LinearLayout c = card();
                        c.addView(label(msg, 14, C_TXT, true), new LinearLayout.LayoutParams(MATCH, WRAP));
                        String meta = (sha.length() > 7 ? sha.substring(0, 7) : sha) + "  ·  " + author + "  ·  " + date;
                        TextView m = label(meta, 11, C_TXT2, false);
                        m.setPadding(0, dp(4), 0, 0);
                        c.addView(m, new LinearLayout.LayoutParams(MATCH, WRAP));
                        listBox.addView(c);
                    }
                } catch (Exception e) {
                    toast("提交解析失败");
                }
            }

            public void fail(int code, String msg) {
                toast("读取提交失败：" + msg);
            }
        });
    }

    // ================= Issues =================

    private void renderIssues() {
        bottomBar.setVisibility(View.GONE);
        setHeader("Issues", true, null, null);

        ScrollView sv = pageScroll();
        LinearLayout col = pageColumn();
        sv.addView(col, new LinearLayout.LayoutParams(MATCH, WRAP));
        showPage(sv);
        listBox = col;
        col.addView(emptyHint("正在读取…"), new LinearLayout.LayoutParams(MATCH, WRAP));

        api.get("/repos/" + owner + "/" + repo + "/issues?state=all&per_page=30", new GhApi.Cb() {
            public void ok(String body) {
                if (listBox == null) {
                    return;
                }
                listBox.removeAllViews();
                try {
                    JSONArray arr = new JSONArray(body);
                    if (arr.length() == 0) {
                        listBox.addView(emptyHint("没有 Issue"), new LinearLayout.LayoutParams(MATCH, WRAP));
                        return;
                    }
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) {
                            continue;
                        }
                        final int num = o.optInt("number", 0);
                        String title = o.optString("title", "");
                        String state = o.optString("state", "");
                        int comments = o.optInt("comments", 0);

                        LinearLayout c = card();
                        c.addView(label("#" + num + "  " + title, 14, C_TXT, true), new LinearLayout.LayoutParams(MATCH, WRAP));
                        TextView m = label(("open".equals(state) ? "打开" : "已关闭") + "  ·  评论 " + comments, 11, C_TXT2, false);
                        m.setPadding(0, dp(4), 0, 0);
                        c.addView(m, new LinearLayout.LayoutParams(MATCH, WRAP));
                        c.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) {
                                openIssue(num);
                            }
                        });
                        listBox.addView(c);
                    }
                } catch (Exception e) {
                    toast("Issue 解析失败");
                }
            }

            public void fail(int code, String msg) {
                toast("读取 Issue 失败：" + msg);
            }
        });
    }

    private void openIssue(final int num) {
        final Runnable page = new Runnable() {
            public void run() {
                issueNumber = num;
                renderIssueDetail();
            }
        };
        openPage(page);
    }

    private void renderIssueDetail() {
        bottomBar.setVisibility(View.GONE);
        setHeader("Issue #" + issueNumber, true, "评论", new View.OnClickListener() {
            public void onClick(View v) {
                commentDialog();
            }
        });

        ScrollView sv = pageScroll();
        LinearLayout col = pageColumn();
        sv.addView(col, new LinearLayout.LayoutParams(MATCH, WRAP));
        showPage(sv);

        listBox = col;
        col.addView(emptyHint("正在读取…"), new LinearLayout.LayoutParams(MATCH, WRAP));

        api.get("/repos/" + owner + "/" + repo + "/issues/" + issueNumber, new GhApi.Cb() {
            public void ok(String body) {
                if (listBox == null) {
                    return;
                }
                listBox.removeAllViews();
                try {
                    JSONObject o = new JSONObject(body);
                    String title = o.optString("title", "");
                    String state = o.optString("state", "");
                    String user = "";
                    JSONObject u = o.optJSONObject("user");
                    if (u != null) {
                        user = u.optString("login", "");
                    }
                    String text = o.optString("body", "");
                    if ("null".equals(text)) {
                        text = "";
                    }

                    LinearLayout c = card();
                    c.addView(label(title, 17, C_TXT, true), new LinearLayout.LayoutParams(MATCH, WRAP));
                    TextView m = label(("open".equals(state) ? "打开" : "已关闭") + "  ·  @" + user, 11, C_TXT2, false);
                    m.setPadding(0, dp(4), 0, dp(8));
                    c.addView(m, new LinearLayout.LayoutParams(MATCH, WRAP));
                    TextView b = label(text, 13, C_TXT, false);
                    b.setTextIsSelectable(true);
                    c.addView(b, new LinearLayout.LayoutParams(MATCH, WRAP));
                    listBox.addView(c);

                    loadComments();
                } catch (Exception e) {
                    toast("解析失败");
                }
            }

            public void fail(int code, String msg) {
                toast("读取失败：" + msg);
            }
        });
    }

    private void loadComments() {
        final LinearLayout box = listBox;
        if (box == null) {
            return;
        }
        TextView h = label("评论", 13, C_ACCENT_D, true);
        h.setPadding(dp(12), dp(14), dp(12), dp(4));
        box.addView(h, new LinearLayout.LayoutParams(MATCH, WRAP));

        api.get("/repos/" + owner + "/" + repo + "/issues/" + issueNumber + "/comments?per_page=30", new GhApi.Cb() {
            public void ok(String body) {
                if (box == null) {
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(body);
                    if (arr.length() == 0) {
                        TextView t = label("还没有评论", 12, C_TXT2, false);
                        t.setPadding(dp(12), dp(4), dp(12), dp(4));
                        box.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
                        return;
                    }
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) {
                            continue;
                        }
                        JSONObject u = o.optJSONObject("user");
                        String who = u == null ? "" : u.optString("login", "");
                        String text = o.optString("body", "");
                        LinearLayout c = card();
                        c.addView(label("@" + who, 11, C_ACCENT_D, true), new LinearLayout.LayoutParams(MATCH, WRAP));
                        TextView t = label(text, 12, C_TXT, false);
                        t.setPadding(0, dp(3), 0, 0);
                        c.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
                        box.addView(c);
                    }
                } catch (Exception e) {
                    toast("评论解析失败");
                }
            }

            public void fail(int code, String msg) {
                toast("读取评论失败：" + msg);
            }
        });
    }

    private void commentDialog() {
        askMulti("发表评论", "", new OnText() {
            public void on(String s) {
                if (s.trim().length() == 0) {
                    return;
                }
                JSONObject body = new JSONObject();
                try {
                    body.put("body", s);
                } catch (Exception ignored) {
                }
                showBusy("正在发送…");
                api.post("/repos/" + owner + "/" + repo + "/issues/" + issueNumber + "/comments", body.toString(), new GhApi.Cb() {
                    public void ok(String b) {
                        hideBusy();
                        toast("评论已发出");
                        renderIssueDetail();
                    }

                    public void fail(int code, String m) {
                        hideBusy();
                        toast("评论失败：" + m);
                    }
                });
            }
        });
    }

    // ================= 新建仓库 =================

    private void newRepoDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(4));

        box.addView(label("仓库名", 12, C_TXT2, false), new LinearLayout.LayoutParams(MATCH, WRAP));
        final EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setTextSize(14);
        name.setHint("例如 duiyu-github");
        box.addView(name, new LinearLayout.LayoutParams(MATCH, WRAP));

        box.addView(label("简介（可空）", 12, C_TXT2, false), new LinearLayout.LayoutParams(MATCH, WRAP));
        final EditText desc = new EditText(this);
        desc.setSingleLine(true);
        desc.setTextSize(14);
        desc.setHint("一句话说明");
        box.addView(desc, new LinearLayout.LayoutParams(MATCH, WRAP));

        final android.widget.CheckBox priv = new android.widget.CheckBox(this);
        priv.setText("私有仓库");
        priv.setTextSize(13);
        priv.setTextColor(C_TXT);
        box.addView(priv, new LinearLayout.LayoutParams(MATCH, WRAP));

        final android.widget.CheckBox init = new android.widget.CheckBox(this);
        init.setText("自动创建 README 初始提交");
        init.setTextSize(13);
        init.setTextColor(C_TXT);
        init.setChecked(true);
        box.addView(init, new LinearLayout.LayoutParams(MATCH, WRAP));

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("新建仓库")
                .setView(box)
                .setPositiveButton("创建", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        String n = name.getText().toString().trim();
                        if (n.length() == 0) {
                            toast("填个仓库名");
                            return;
                        }
                        JSONObject body = new JSONObject();
                        try {
                            body.put("name", n);
                            body.put("description", desc.getText().toString().trim());
                            body.put("private", priv.isChecked());
                            body.put("auto_init", init.isChecked());
                        } catch (Exception ignored) {
                        }
                        showBusy("正在创建…");
                        api.post("/user/repos", body.toString(), new GhApi.Cb() {
                            public void ok(String b) {
                                hideBusy();
                                toast("仓库已创建");
                                switchTab(MODE_REPOS);
                            }

                            public void fail(int code, String m) {
                                hideBusy();
                                toast("创建失败：" + m);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
    }

    // ================= 下载 =================

    private void downloadZipFlow() {
        fileSaveMode = 0;
        String fname = repo + "-" + (branch.length() > 0 ? branch : "main") + ".zip";
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        i.putExtra(Intent.EXTRA_TITLE, fname);
        try {
            startActivityForResult(i, REQ_SAVE);
        } catch (Exception e) {
            toast("系统没有文件保存器");
        }
    }

    private void saveZipTo(final Uri outUri) {
        showBusy("正在下载仓库…");
        final File tmp = new File(getCacheDir(), "repo-download.zip");
        String url = "/repos/" + owner + "/" + repo + "/zipball/" + Uri.encode(branch);
        api.download(url, tmp, new GhApi.Prog() {
            public void onProgress(final long done, final long total) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (pd != null && total > 0) {
                            pd.setMessage("下载中 " + (done * 100 / total) + "%");
                        }
                    }
                });
            }
        }, new GhApi.Cb() {
            public void ok(String p) {
                final File src = tmp;
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            InputStream in = new java.io.FileInputStream(src);
                            OutputStream os = getContentResolver().openOutputStream(outUri);
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                os.write(buf, 0, n);
                            }
                            os.flush();
                            os.close();
                            in.close();
                            src.delete();
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    hideBusy();
                                    toast("已保存到本地");
                                }
                            });
                        } catch (final Exception e) {
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    hideBusy();
                                    toast("写文件失败：" + e.getMessage());
                                }
                            });
                        }
                    }
                }).start();
            }

            public void fail(int code, String m) {
                hideBusy();
                toast("下载失败：" + m);
            }
        });
    }

    private void downloadFileFlow() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/octet-stream");
        i.putExtra(Intent.EXTRA_TITLE, fileName(filePath));
        pendingSaveUri = null;
        fileSaveMode = 1;
        try {
            startActivityForResult(i, REQ_SAVE);
        } catch (Exception e) {
            toast("系统没有文件保存器");
        }
    }

    private void saveFileTo(final Uri outUri) {
        showBusy("正在下载文件…");
        final File tmp = new File(getCacheDir(), "single-file.bin");
        new Thread(new Runnable() {
            public void run() {
                GhApi.Res r = api.syncDownload("application/vnd.github.raw",
                        "/repos/" + owner + "/" + repo + "/contents/" + encodePath(filePath) + "?ref=" + Uri.encode(branch), tmp);
                final GhApi.Res fr = r;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (!fr.ok()) {
                            hideBusy();
                            toast("下载失败：" + (fr.err != null ? fr.err : ("HTTP " + fr.code)));
                            return;
                        }
                        try {
                            InputStream in = new java.io.FileInputStream(tmp);
                            OutputStream os = getContentResolver().openOutputStream(outUri);
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                os.write(buf, 0, n);
                            }
                            os.flush();
                            os.close();
                            in.close();
                            tmp.delete();
                            hideBusy();
                            toast("已保存到本地");
                        } catch (Exception e) {
                            hideBusy();
                            toast("写文件失败：" + e.getMessage());
                        }
                    }
                });
            }
        }).start();
    }

    // ================= 上传本地文件夹 =================

    private void uploadDirFlow() {
        if (branch.length() == 0) {
            toast("先确定分支");
            return;
        }
        askMulti("提交说明", "从堆域 Github 上传文件夹", new OnText() {
            public void on(final String msg) {
                pendingCommitMsg = msg.trim().length() == 0 ? "从堆域 Github 上传文件夹" : msg.trim();
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    startActivityForResult(i, REQ_DIR);
                } catch (Exception e) {
                    toast("系统没有文件夹选择器");
                }
            }
        });
    }

    private void startUpload(final Uri treeUri) {
        showBusy("正在读取本地文件夹…");
        new Thread(new Runnable() {
            public void run() {
                final ArrayList<FEntry> entries = new ArrayList<FEntry>();
                int[] cnt = new int[1];
                collectTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri), "", entries, cnt);
                if (entries.size() == 0) {
                    postErr("这个文件夹是空的，或者读不到文件");
                    return;
                }
                if (entries.size() > 400) {
                    postErr("一次最多 400 个文件，现在 " + entries.size() + " 个，先分批传");
                    return;
                }
                uploadEntries(entries, pendingCommitMsg);
            }
        }).start();
    }

    private void postErr(final String msg) {
        runOnUiThread(new Runnable() {
            public void run() {
                hideBusy();
                toast(msg);
            }
        });
    }

    private void collectTree(Uri treeUri, String docId, String prefix, ArrayList<FEntry> out, int[] cnt) {
        if (cnt[0] > 800) {
            return;
        }
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
        Cursor c = null;
        try {
            c = getContentResolver().query(children, new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
            }, null, null, null);
            if (c == null) {
                return;
            }
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                long size = c.getLong(3);
                if (name == null || name.length() == 0) {
                    continue;
                }
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    collectTree(treeUri, id, prefix + name + "/", out, cnt);
                } else {
                    out.add(new FEntry(prefix + name, DocumentsContract.buildDocumentUriUsingTree(treeUri, id), size));
                    cnt[0]++;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) {
                c.close();
            }
        }
    }

    private byte[] readBytes(Uri u) throws Exception {
        InputStream in = getContentResolver().openInputStream(u);
        if (in == null) {
            throw new Exception("读不到文件");
        }
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            bo.write(buf, 0, n);
        }
        in.close();
        return bo.toByteArray();
    }

    private void uploadEntries(final ArrayList<FEntry> entries, final String message) {
        new Thread(new Runnable() {
            public void run() {
                JSONArray treeArr = new JSONArray();
                long total = 0;
                for (int i = 0; i < entries.size(); i++) {
                    FEntry fe = entries.get(i);
                    final int idx = i;
                    try {
                        byte[] data = readBytes(fe.uri);
                        if (data.length > 45 * 1024 * 1024) {
                            postErr("文件太大：" + fe.path + "（单文件限 45MB）");
                            return;
                        }
                        total += data.length;
                        if (total > 180L * 1024 * 1024) {
                            postErr("总量超过 180MB，先分批传");
                            return;
                        }
                        JSONObject body = new JSONObject();
                        body.put("content", b64(data));
                        body.put("encoding", "base64");
                        GhApi.Res r = api.sync("POST", "/repos/" + owner + "/" + repo + "/git/blobs", body.toString());
                        if (!r.ok()) {
                            postErr("上传失败：" + fe.path + "\n" + brief(r.body));
                            return;
                        }
                        JSONObject te = new JSONObject();
                        te.put("path", fe.path);
                        te.put("mode", "100644");
                        te.put("type", "blob");
                        te.put("sha", new JSONObject(r.body).optString("sha", ""));
                        treeArr.put(te);
                        setBusyText("上传 " + (idx + 1) + "/" + entries.size() + "：" + fe.path);
                    } catch (Exception e) {
                        postErr("读取失败：" + fe.path + "（" + e.getMessage() + "）");
                        return;
                    }
                }

                GhApi.Res ref = api.sync("GET", "/repos/" + owner + "/" + repo + "/git/ref/heads/" + Uri.encode(branch), null);
                String headSha = null;
                String baseTree = null;
                if (ref.ok()) {
                    try {
                        headSha = new JSONObject(ref.body).optJSONObject("object").optString("sha", "");
                        GhApi.Res com = api.sync("GET", "/repos/" + owner + "/" + repo + "/git/commits/" + headSha, null);
                        if (com.ok()) {
                            baseTree = new JSONObject(com.body).optJSONObject("tree").optString("sha", "");
                        }
                    } catch (Exception ignored) {
                    }
                } else {
                    JSONObject init = new JSONObject();
                    try {
                        init.put("message", "初始化仓库");
                        init.put("content", b64(" ".getBytes("UTF-8")));
                        init.put("branch", branch);
                    } catch (Exception ignored) {
                    }
                    api.sync("PUT", "/repos/" + owner + "/" + repo + "/contents/README.md", init.toString());
                    GhApi.Res ref2 = api.sync("GET", "/repos/" + owner + "/" + repo + "/git/ref/heads/" + Uri.encode(branch), null);
                    if (ref2.ok()) {
                        try {
                            headSha = new JSONObject(ref2.body).optJSONObject("object").optString("sha", "");
                            GhApi.Res com2 = api.sync("GET", "/repos/" + owner + "/" + repo + "/git/commits/" + headSha, null);
                            if (com2.ok()) {
                                baseTree = new JSONObject(com2.body).optJSONObject("tree").optString("sha", "");
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }

                JSONObject treeBody = new JSONObject();
                try {
                    if (baseTree != null && baseTree.length() > 0) {
                        treeBody.put("base_tree", baseTree);
                    }
                    treeBody.put("tree", treeArr);
                } catch (Exception ignored) {
                }
                setBusyText("正在生成目录树…");
                GhApi.Res tr = api.sync("POST", "/repos/" + owner + "/" + repo + "/git/trees", treeBody.toString());
                if (!tr.ok()) {
                    postErr("生成目录树失败：" + brief(tr.body));
                    return;
                }
                String newTree = "";
                try {
                    newTree = new JSONObject(tr.body).optString("sha", "");
                } catch (Exception ignored) {
                }

                JSONObject commitBody = new JSONObject();
                try {
                    commitBody.put("message", message);
                    commitBody.put("tree", newTree);
                    JSONArray parents = new JSONArray();
                    if (headSha != null && headSha.length() > 0) {
                        parents.put(headSha);
                    }
                    commitBody.put("parents", parents);
                } catch (Exception ignored) {
                }
                setBusyText("正在生成提交…");
                GhApi.Res cm = api.sync("POST", "/repos/" + owner + "/" + repo + "/git/commits", commitBody.toString());
                if (!cm.ok()) {
                    postErr("生成提交失败：" + brief(cm.body));
                    return;
                }
                String newCommit = "";
                try {
                    newCommit = new JSONObject(cm.body).optString("sha", "");
                } catch (Exception ignored) {
                }

                setBusyText("正在更新分支…");
                JSONObject patch = new JSONObject();
                try {
                    patch.put("sha", newCommit);
                    patch.put("force", false);
                } catch (Exception ignored) {
                }
                GhApi.Res pr = api.sync("PATCH", "/repos/" + owner + "/" + repo + "/git/refs/heads/" + Uri.encode(branch), patch.toString());
                if (!pr.ok()) {
                    postErr("更新分支失败：" + brief(pr.body));
                    return;
                }

                runOnUiThread(new Runnable() {
                    public void run() {
                        hideBusy();
                        toast("已提交 " + entries.size() + " 个文件到 " + branch);
                        if (fileBox != null) {
                            loadTree();
                        }
                    }
                });
            }
        }).start();
    }

    private String brief(String body) {
        if (body == null || body.length() == 0) {
            return "空响应";
        }
        try {
            JSONObject o = new JSONObject(body);
            String m = o.optString("message", "");
            if (m.length() > 0) {
                return m;
            }
        } catch (Exception ignored) {
        }
        return body.length() > 200 ? body.substring(0, 200) : body;
    }

    private void setBusyText(final String s) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (pd != null) {
                    pd.setMessage(s);
                }
            }
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri u = data.getData();
        if (req == REQ_DIR) {
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            startUpload(u);
        } else if (req == REQ_SAVE) {
            if (fileSaveMode == 1) {
                fileSaveMode = 0;
                saveFileTo(u);
            } else {
                saveZipTo(u);
            }
        }
    }

    // ================= 通用小工具 =================

    private String b64(byte[] data) {
        return Base64.encodeToString(data, Base64.NO_WRAP);
    }

    private String humanSize(long n) {
        if (n < 1024) {
            return n + " B";
        }
        if (n < 1024 * 1024) {
            return (n / 1024) + " KB";
        }
        return (n / 1024 / 1024) + " MB";
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void showBusy(String msg) {
        hideBusy();
        pd = new ProgressDialog(this);
        pd.setMessage(msg);
        pd.setCancelable(false);
        pd.show();
    }

    private void hideBusy() {
        if (pd != null) {
            try {
                pd.dismiss();
            } catch (Exception ignored) {
            }
            pd = null;
        }
    }

    private void confirm(String title, String msg, final Runnable ok) {
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        ok.run();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        d.show();
    }

    private void askOneLine(String title, String hint, String value, final OnText ok) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), dp(4));

        EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setTextSize(14);
        et.setHint(hint);
        et.setText(value);
        box.addView(et, new LinearLayout.LayoutParams(MATCH, WRAP));

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        ok.on(et.getText().toString());
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
    }

    private void askMulti(String title, String value, final OnText ok) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(6), dp(12), dp(2));

        EditText et = new EditText(this);
        et.setTextSize(13);
        et.setTextColor(C_TXT);
        et.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
        et.setGravity(Gravity.TOP | Gravity.LEFT);
        et.setMinLines(6);
        et.setMaxLines(14);
        et.setText(value);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box.addView(et, new LinearLayout.LayoutParams(MATCH, dp(220)));

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("提交", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int which) {
                        ok.on(et.getText().toString());
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
    }

    private void copyText(String s) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("duiyu", s));
        } catch (Exception ignored) {
        }
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
        } catch (Exception e) {
            toast("没有可用的浏览器");
        }
    }
}
