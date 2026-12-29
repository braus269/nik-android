package ru.nikcalc.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ru.nikcalc.android.data.ConfigCodec;
import ru.nikcalc.android.data.FormulaRepository;
import ru.nikcalc.android.data.HistoryStore;
import ru.nikcalc.android.data.ListRow;
import ru.nikcalc.android.data.MemoryItem;
import ru.nikcalc.android.data.SettingsStore;
import ru.nikcalc.android.engine.AppSettings;
import ru.nikcalc.android.engine.BuiltinEngine;
import ru.nikcalc.android.engine.ConstantsUtil;
import ru.nikcalc.android.engine.EvalEngine;
import ru.nikcalc.android.engine.EvalException;
import ru.nikcalc.android.engine.Formula;
import ru.nikcalc.android.engine.NumberFormatUtil;

public class MemoryActivity extends Activity {
    private List<MemoryItem> items = new ArrayList<>();
    private MemoryAdapter adapter;
    private ListView list;
    private TextView empty;
    private TextView info;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_memory);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Память Калькулятора");
        }
        list = findViewById(R.id.memoryList);
        empty = findViewById(R.id.memoryEmpty);
        info = findViewById(R.id.memoryInfo);
        adapter = new MemoryAdapter();
        list.setAdapter(adapter);
        list.setEmptyView(empty);
        list.setOnItemClickListener((parent, view, position, id) -> showItemMenu(position));
        findViewById(R.id.btnMemoryAdd).setOnClickListener(v -> showEditDialog(-1));
        findViewById(R.id.btnMemoryClear).setOnClickListener(v -> confirmClear());
        findViewById(R.id.btnMemoryToList).setOnClickListener(v -> sendToList());
        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void load() {
        items = HistoryStore.load(this);
        adapter.notifyDataSetChanged();
        if (getActionBar() != null) getActionBar().setSubtitle("Записей: " + items.size());
        info.setText("Память Калькулятора. Записей: " + items.size() + ". Нажмите на запись для действий.");
    }

    private void persist() {
        AppSettings s = SettingsStore.load(this);
        while (items.size() > Math.max(10, s.memoryLimit)) items.remove(0);
        HistoryStore.save(this, items);
        adapter.notifyDataSetChanged();
        if (getActionBar() != null) getActionBar().setSubtitle("Записей: " + items.size());
    }

    private void confirmClear() {
        if (items.isEmpty()) return;
        new AlertDialog.Builder(this)
                .setTitle("Очистить память?")
                .setMessage("Все сохранённые вычисления будут удалены.")
                .setPositiveButton("Очистить", (d, w) -> { items.clear(); persist(); load(); })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showEditDialog(int position) {
        MemoryItem existing = position >= 0 && position < items.size() ? items.get(position) : null;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiUtil.dp(this, 20), UiUtil.dp(this, 8), UiUtil.dp(this, 20), UiUtil.dp(this, 8));
        EditText expression = edit("Выражение", existing == null ? "" : existing.expression);
        EditText result = edit("Результат", existing == null ? "" : existing.result);
        EditText note = edit("Примечание", existing == null ? "" : existing.note);
        box.addView(label("Выражение")); box.addView(expression);
        box.addView(label("Результат")); box.addView(result);
        box.addView(label("Примечание")); box.addView(note);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Добавить запись" : "Изменить запись")
                .setView(box)
                .setPositiveButton(existing == null ? "Добавить" : "Сохранить", null)
                .setNegativeButton("Отмена", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String expr = expression.getText().toString().trim();
            String res = result.getText().toString().trim();
            String nt = note.getText().toString().trim();
            if (expr.isEmpty() && res.isEmpty()) {
                Toast.makeText(this, "Введите выражение или результат", Toast.LENGTH_SHORT).show();
                return;
            }
            if (res.isEmpty() && !expr.isEmpty()) {
                AppSettings s = SettingsStore.load(this);
                try {
                    Map<String, BigDecimal> constants = ConstantsUtil.buildConstants(s);
                    BigDecimal val = EvalEngine.evaluate(expr, s.angleMode, null, constants);
                    res = NumberFormatUtil.format(val, s);
                    result.setText(res);
                    return;
                } catch (EvalException e) {
                    Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            if (existing == null) {
                items.add(new MemoryItem(expr, res, nt, 0, System.currentTimeMillis()));
            } else {
                existing.expression = expr;
                existing.result = res;
                existing.note = nt;
            }
            persist(); load(); dialog.dismiss();
        }));
        dialog.show();
    }

    private EditText edit(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(15);
        e.setTextColor(getColor(R.color.text_primary));
        e.setBackgroundResource(R.drawable.bg_input);
        e.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 10), UiUtil.dp(this, 10), UiUtil.dp(this, 10));
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, UiUtil.dp(this, 4), 0, UiUtil.dp(this, 10));
        e.setLayoutParams(lp);
        return e;
    }

    private TextView label(String s) {
        return UiUtil.label(this, s, 12, R.color.text_secondary, true);
    }

    private void showItemMenu(int position) {
        MemoryItem item = items.get(position);
        String[] options = {"Вставить выражение", "Вставить результат", "Редактировать", "Примечание", "Переместить вверх", "Переместить вниз", "Удалить"};
        new AlertDialog.Builder(this)
                .setTitle("Запись №" + (position + 1) + ": " + item.expression)
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0: insertExpressionIntoMain(item); break;
                        case 1: insertResultIntoMain(item); break;
                        case 2: showEditDialog(position); break;
                        case 3: editNote(position); break;
                        case 4: move(position, -1); break;
                        case 5: move(position, 1); break;
                        case 6: delete(position); break;
                    }
                })
                .show();
    }

    private void insertExpressionIntoMain(MemoryItem item) {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("insert_text", item.expression);
        i.putExtra("selected_code", item.calcCode > 0 ? item.calcCode : 0);
        startActivity(i);
    }

    private void insertResultIntoMain(MemoryItem item) {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("insert_text", item.result);
        i.putExtra("selected_code", 0);
        startActivity(i);
    }

    private void editNote(int position) {
        MemoryItem item = items.get(position);
        EditText e = edit("Примечание", item.note);
        new AlertDialog.Builder(this)
                .setTitle("Примечание к записи №" + (position + 1))
                .setView(e)
                .setPositiveButton("Сохранить", (d, w) -> { item.note = e.getText().toString().trim(); persist(); load(); })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void move(int position, int delta) {
        int to = position + delta;
        if (to < 0 || to >= items.size()) return;
        MemoryItem item = items.remove(position);
        items.add(to, item);
        persist(); load();
    }

    private void delete(int position) {
        if (position < 0 || position >= items.size()) return;
        items.remove(position);
        persist(); load();
    }

    private void sendToList() {
        if (items.isEmpty()) {
            Toast.makeText(this, "Память пуста", Toast.LENGTH_SHORT).show();
            return;
        }
        AppSettings current = SettingsStore.load(this);
        FormulaRepository repo = FormulaRepository.get(this);
        Pattern refPattern = Pattern.compile("\\[([^\\]]*)\\]");
        List<ListRow> rows = new ArrayList<>();
        for (MemoryItem m : items) {
            boolean added = false;
            if (m.calcCode > 0) {
                Formula f = repo.byCode(m.calcCode);
                if (f != null && !f.special) {
                    List<String> args = new ArrayList<>();
                    Matcher matcher = refPattern.matcher(m.expression == null ? "" : m.expression);
                    while (matcher.find()) args.add(matcher.group(1));
                    if (!args.isEmpty()) {
                        String expr = BuiltinEngine.substitutedExpression(f, args, current);
                        if (expr != null && !expr.trim().isEmpty()) {
                            rows.add(new ListRow(expr, m.result, m.note, true));
                            added = true;
                        }
                    }
                }
            }
            if (!added) {
                String expr = m.expression == null ? "" : m.expression;
                String note = m.note == null ? "" : m.note;
                if (m.calcCode > 0) {
                    // A special calculation cannot be expressed as a single formula in a list cell.
                    // Keep its result as a disabled constant row instead of misinterpreting brackets.
                    expr = m.result == null ? "" : m.result;
                    note = (note.isEmpty() ? "" : note + " · ") + "результат из памяти";
                    rows.add(new ListRow(expr, m.result, note, false));
                } else {
                    rows.add(new ListRow(expr, m.result, note, true));
                }
            }
        }
        Intent i = new Intent(this, ListsActivity.class);
        i.putExtra("sl_text", ConfigCodec.toSl(rows));
        i.putExtra("from_memory", true);
        startActivity(i);
    }

    private class MemoryAdapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            MemoryItem item = items.get(position);
            LinearLayout outer = new LinearLayout(MemoryActivity.this);
            outer.setOrientation(LinearLayout.VERTICAL);
            outer.setPadding(UiUtil.dp(MemoryActivity.this, 12), UiUtil.dp(MemoryActivity.this, 5),
                    UiUtil.dp(MemoryActivity.this, 12), UiUtil.dp(MemoryActivity.this, 5));
            LinearLayout card = new LinearLayout(MemoryActivity.this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            TextView num = UiUtil.label(MemoryActivity.this, "№ " + (position + 1), 11, R.color.text_secondary, false);
            card.addView(num);
            TextView expr = UiUtil.label(MemoryActivity.this, item.expression, 13, R.color.text_secondary, false);
            expr.setTypeface(android.graphics.Typeface.MONOSPACE);
            expr.setMaxLines(3);
            card.addView(expr);
            TextView res = UiUtil.label(MemoryActivity.this, "= " + item.result, 19, R.color.primary, true);
            res.setTypeface(android.graphics.Typeface.MONOSPACE);
            card.addView(res);
            if (item.note != null && !item.note.isEmpty()) {
                TextView note = UiUtil.label(MemoryActivity.this, item.note, 11, R.color.text_secondary, false);
                card.addView(note);
            }
            outer.addView(card);
            return outer;
        }
    }
}
