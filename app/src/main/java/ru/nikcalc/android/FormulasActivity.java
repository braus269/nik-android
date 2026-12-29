package ru.nikcalc.android;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseExpandableListAdapter;
import android.widget.EditText;
import android.widget.ExpandableListView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ru.nikcalc.android.data.FormulaRepository;
import ru.nikcalc.android.engine.Formula;

public class FormulasActivity extends Activity {
    private FormulaRepository repo;
    private ExpandableListView list;
    private FormulaAdapter adapter;
    private EditText search;
    private TextView info;
    private List<Formula> groups = new ArrayList<>();
    private List<List<Formula>> children = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_formulas);
        repo = FormulaRepository.get(this);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Формулы");
            getActionBar().setSubtitle("115 инженерных расчётов");
        }
        list = findViewById(R.id.formulaList);
        search = findViewById(R.id.formulaSearch);
        info = findViewById(R.id.formulaSearchInfo);
        adapter = new FormulaAdapter();
        list.setAdapter(adapter);
        list.setOnChildClickListener((parent, v, groupPosition, childPosition, id) -> {
            Formula f = children.get(groupPosition).get(childPosition);
            Intent i = new Intent(this, FormulaDetailActivity.class);
            i.putExtra("code", f.code);
            startActivity(i);
            return true;
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { rebuild(s.toString()); }
        });
        rebuild("");
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void rebuild(String query) {
        groups.clear(); children.clear();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        int found = 0;
        for (Formula root : repo.roots()) {
            List<Formula> all = repo.leavesUnder(root.code);
            List<Formula> matches = new ArrayList<>();
            for (Formula f : all) {
                if (q.isEmpty() || f.path.toLowerCase(Locale.ROOT).contains(q) || f.title.toLowerCase(Locale.ROOT).contains(q)) {
                    matches.add(f);
                }
            }
            if (!matches.isEmpty()) {
                groups.add(root);
                children.add(matches);
                found += matches.size();
            }
        }
        adapter.notifyDataSetChanged();
        info.setText(q.isEmpty() ? "Выберите раздел и расчёт" : "Найдено расчётов: " + found);
        if (!q.isEmpty()) {
            for (int i = 0; i < groups.size(); i++) list.expandGroup(i);
        }
    }

    private class FormulaAdapter extends BaseExpandableListAdapter {
        @Override public int getGroupCount() { return groups.size(); }
        @Override public int getChildrenCount(int g) { return children.get(g).size(); }
        @Override public Object getGroup(int g) { return groups.get(g); }
        @Override public Object getChild(int g, int c) { return children.get(g).get(c); }
        @Override public long getGroupId(int g) { return groups.get(g).code; }
        @Override public long getChildId(int g, int c) { return children.get(g).get(c).code; }
        @Override public boolean hasStableIds() { return true; }
        @Override public boolean isChildSelectable(int g, int c) { return true; }

        @Override
        public View getGroupView(int groupPosition, boolean isExpanded, View convertView, ViewGroup parent) {
            LinearLayout row = new LinearLayout(FormulasActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_chip);
            row.setPadding(UiUtil.dp(FormulasActivity.this, 14), UiUtil.dp(FormulasActivity.this, 12),
                    UiUtil.dp(FormulasActivity.this, 14), UiUtil.dp(FormulasActivity.this, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(UiUtil.dp(FormulasActivity.this, 4), UiUtil.dp(FormulasActivity.this, 4), UiUtil.dp(FormulasActivity.this, 4), UiUtil.dp(FormulasActivity.this, 4));
            row.setLayoutParams(lp);
            TextView title = UiUtil.label(FormulasActivity.this, groups.get(groupPosition).title, 16, R.color.primary, true);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(title);
            TextView count = UiUtil.label(FormulasActivity.this, String.valueOf(getChildrenCount(groupPosition)), 13, R.color.primary, false);
            row.addView(count);
            TextView arrow = UiUtil.label(FormulasActivity.this, isExpanded ? "▾" : "▸", 18, R.color.primary, true);
            arrow.setPadding(UiUtil.dp(FormulasActivity.this, 8), 0, 0, 0);
            row.addView(arrow);
            return row;
        }

        @Override
        public View getChildView(int groupPosition, int childPosition, boolean isLastChild, View convertView, ViewGroup parent) {
            Formula f = children.get(groupPosition).get(childPosition);
            LinearLayout row = new LinearLayout(FormulasActivity.this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card);
            row.setPadding(UiUtil.dp(FormulasActivity.this, 16), UiUtil.dp(FormulasActivity.this, 12),
                    UiUtil.dp(FormulasActivity.this, 16), UiUtil.dp(FormulasActivity.this, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(UiUtil.dp(FormulasActivity.this, 4), UiUtil.dp(FormulasActivity.this, 3), UiUtil.dp(FormulasActivity.this, 4), UiUtil.dp(FormulasActivity.this, 3));
            row.setLayoutParams(lp);
            TextView title = UiUtil.label(FormulasActivity.this, f.title, 15, R.color.text_primary, false);
            row.addView(title);
            String path = f.path;
            if (path.startsWith(groups.get(groupPosition).title + " / ")) path = path.substring(groups.get(groupPosition).title.length() + 3);
            if (!path.isEmpty() && !path.equals(f.title)) {
                TextView sub = UiUtil.label(FormulasActivity.this, path, 12, R.color.text_secondary, false);
                sub.setPadding(0, UiUtil.dp(FormulasActivity.this, 3), 0, 0);
                row.addView(sub);
            }
            return row;
        }
    }
}
