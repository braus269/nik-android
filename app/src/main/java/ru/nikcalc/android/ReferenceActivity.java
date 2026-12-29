package ru.nikcalc.android;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.HorizontalScrollView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

import ru.nikcalc.android.data.FormulaRepository;
import ru.nikcalc.android.data.LiteratureRepository;

public class ReferenceActivity extends Activity {
    private LinearLayout content;
    private ScrollView scroll;
    private Button tabBook, tabEncyclopedia, tabLiterature;
    private JSONObject reference;
    private JSONObject encyclopedia;
    private JSONObject book;
    private String currentSection = "book";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reference);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Справочник и энциклопедия");
            getActionBar().setSubtitle("НИК · nikbook.dll · nikenti.dll");
        }
        content = findViewById(R.id.referenceContent);
        scroll = findViewById(R.id.referenceScroll);
        tabBook = findViewById(R.id.btnTabBook);
        tabEncyclopedia = findViewById(R.id.btnTabEncyclopedia);
        tabLiterature = findViewById(R.id.btnTabLiterature);
        try {
            reference = new JSONObject(FormulaRepository.readAsset(this, "data/reference.json"));
            book = reference.optJSONObject("book");
            encyclopedia = reference.optJSONObject("encyclopedia");
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось загрузить справочник", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        tabBook.setOnClickListener(v -> showSection("book"));
        tabEncyclopedia.setOnClickListener(v -> showSection("encyclopedia"));
        tabLiterature.setOnClickListener(v -> showSection("literature"));
        String section = getIntent().getStringExtra("section");
        if (!"encyclopedia".equals(section) && !"literature".equals(section)) section = "book";
        showSection(section);
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void styleTab(Button b, boolean active) {
        b.setBackgroundResource(active ? R.drawable.bg_button_primary : R.drawable.bg_button_secondary);
        b.setTextColor(getColor(active ? R.color.white : R.color.primary));
    }

    private void showSection(String section) {
        currentSection = section;
        styleTab(tabBook, "book".equals(section));
        styleTab(tabEncyclopedia, "encyclopedia".equals(section));
        styleTab(tabLiterature, "literature".equals(section));
        content.removeAllViews();
        scroll.scrollTo(0, 0);
        if ("encyclopedia".equals(section)) buildEncyclopedia();
        else if ("literature".equals(section)) buildLiterature();
        else buildBook();
        addFooter();
    }

    private LinearLayout newCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, UiUtil.dp(this, 4), 0, UiUtil.dp(this, 4));
        card.setLayoutParams(lp);
        content.addView(card);
        return card;
    }

    private TextView paragraph(LinearLayout parent, CharSequence text, int colorRes, float sizeSp, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(getColor(colorRes));
        tv.setTextSize(sizeSp);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLineSpacing(0, 1.12f);
        tv.setPadding(0, UiUtil.dp(this, 3), 0, UiUtil.dp(this, 3));
        parent.addView(tv);
        return tv;
    }

    private void cardTitle(LinearLayout card, String title) {
        paragraph(card, title, R.color.primary, 18, true);
    }

    private void addSmallSpace(LinearLayout card) {
        android.view.View v = new android.view.View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 4)));
        card.addView(v);
    }

    private void buildBook() {
        if (book == null) return;
        LinearLayout intro = newCard();
        cardTitle(intro, book.optString("title", "Справочник"));
        paragraph(intro, book.optString("about", ""), R.color.text_primary, 14, false);
        JSONArray notes = book.optJSONArray("notes");
        if (notes != null) {
            for (int i = 0; i < notes.length(); i++) paragraph(intro, notes.optString(i, ""), R.color.text_secondary, 13, false);
        }
        JSONArray tabs = book.optJSONArray("tabs");
        if (tabs != null) {
            for (int ti = 0; ti < tabs.length(); ti++) {
                JSONObject tab = tabs.optJSONObject(ti);
                if (tab == null) continue;
                LinearLayout card = newCard();
                cardTitle(card, tab.optString("title", ""));
                JSONArray lines = tab.optJSONArray("lines");
                if (lines != null) {
                    StringBuilder sb = new StringBuilder();
                    for (int li = 0; li < lines.length(); li++) {
                        if (li > 0) sb.append('\n');
                        sb.append(lines.optString(li, ""));
                    }
                    TextView body = paragraph(card, sb.toString(), R.color.text_primary, 14, false);
                    body.setTypeface(Typeface.MONOSPACE);
                    body.setLineSpacing(0, 1.2f);
                }
            }
        }
        JSONArray constants = book.optJSONArray("constants");
        if (constants != null) {
            LinearLayout card = newCard();
            cardTitle(card, "Основные фундаментальные константы");
            for (int i = 0; i < constants.length(); i++) {
                JSONObject c = constants.optJSONObject(i);
                if (c == null) continue;
                String text = c.optString("n", "") + ". " + c.optString("name", "") + " = " + c.optString("value", "")
                        + (c.optString("unit", "").isEmpty() ? "" : " " + c.optString("unit", ""));
                paragraph(card, text, R.color.text_primary, 13, false);
            }
        }
        JSONArray sources = book.optJSONArray("sources");
        if (sources != null && sources.length() > 0) {
            LinearLayout card = newCard();
            cardTitle(card, "Источники");
            for (int i = 0; i < sources.length(); i++) paragraph(card, sources.optString(i, ""), R.color.text_secondary, 12, false);
        }
    }

    private void buildEncyclopedia() {
        if (encyclopedia == null) return;
        LinearLayout intro = newCard();
        cardTitle(intro, encyclopedia.optString("title", "ЭНТИ"));
        paragraph(intro, encyclopedia.optString("preface", ""), R.color.text_primary, 14, false);
        paragraph(intro, encyclopedia.optString("about", ""), R.color.text_secondary, 13, false);
        JSONArray lit = encyclopedia.optJSONArray("literature");
        if (lit != null && lit.length() > 0) {
            addSmallSpace(intro);
            paragraph(intro, "Литература", R.color.primary, 14, true);
            for (int i = 0; i < lit.length(); i++) paragraph(intro, "• " + lit.optString(i, ""), R.color.text_secondary, 12, false);
        }
        JSONArray topics = encyclopedia.optJSONArray("topics");
        if (topics == null) return;
        for (int ti = 0; ti < topics.length(); ti++) {
            JSONObject topic = topics.optJSONObject(ti);
            if (topic == null) continue;
            LinearLayout card = newCard();
            cardTitle(card, topic.optString("title", ""));
            String introText = topic.optString("intro", "");
            if (!introText.isEmpty()) paragraph(card, introText, R.color.text_secondary, 13, false);
            JSONArray tables = topic.optJSONArray("tables");
            if (tables != null) {
                for (int tb = 0; tb < tables.length(); tb++) {
                    JSONObject table = tables.optJSONObject(tb);
                    if (table == null) continue;
                    addTable(card, table);
                }
            }
        }
    }

    private void addTable(LinearLayout card, JSONObject table) {
        String caption = table.optString("caption", "");
        if (!caption.isEmpty()) {
            TextView ct = paragraph(card, caption, R.color.primary, 13, true);
            ct.setPadding(0, UiUtil.dp(this, 8), 0, UiUtil.dp(this, 2));
        }
        JSONArray headers = table.optJSONArray("headers");
        JSONArray rows = table.optJSONArray("rows");
        TableLayout tl = new TableLayout(this);
        TableLayout.LayoutParams tlp = new TableLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.setLayoutParams(tlp);
        tl.setPadding(0, UiUtil.dp(this, 2), 0, UiUtil.dp(this, 2));
        if (headers != null) {
            TableRow hr = new TableRow(this);
            hr.setBackgroundColor(0xFFE7F2F4);
            for (int c = 0; c < headers.length(); c++) {
                hr.addView(tableCell(headers.optString(c, ""), true, 0xFF0B5563));
            }
            tl.addView(hr);
        }
        if (rows != null) {
            for (int r = 0; r < rows.length(); r++) {
                JSONArray row = rows.optJSONArray(r);
                if (row == null) continue;
                TableRow tr = new TableRow(this);
                tr.setBackgroundColor((r % 2 == 0) ? 0xFFFFFFFF : 0xFFF4F8FA);
                for (int c = 0; c < row.length(); c++) {
                    tr.addView(tableCell(row.optString(c, ""), false, 0xFF172A3A));
                }
                tl.addView(tr);
            }
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tl);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hl.setMargins(0, UiUtil.dp(this, 2), 0, UiUtil.dp(this, 4));
        hs.setLayoutParams(hl);
        card.addView(hs);
    }

    private TextView tableCell(String text, boolean header, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(header ? 12 : 12.5f);
        if (header) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(UiUtil.dp(this, 8), UiUtil.dp(this, 6), UiUtil.dp(this, 8), UiUtil.dp(this, 6));
        tv.setSingleLine(true);
        return tv;
    }

    private void buildLiterature() {
        LinearLayout card = newCard();
        cardTitle(card, "Литература");
        paragraph(card, "Ссылки из файла Nik.lit оригинального НИК. В расчётах используются обозначения источников Lit-00…Lit-26.", R.color.text_secondary, 13, false);
        List<String> sources = LiteratureRepository.get(this).sources();
        for (String s : sources) paragraph(card, s, R.color.text_primary, 12.5f, false);
    }

    private void addFooter() {
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(this);
        tv.setText("Оригинальные справочник nikbook.dll, энциклопедия nikenti.dll и литература НИК созданы Владиславом Волковым.\nhttps://www.agrovodcom.ru/prog_nik.php");
        tv.setTextSize(11);
        tv.setTextColor(getColor(R.color.text_secondary));
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 16), UiUtil.dp(this, 10), UiUtil.dp(this, 10));
        footer.addView(tv);
        content.addView(footer);
    }

}
