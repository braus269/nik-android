package ru.nikcalc.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ru.nikcalc.android.data.ConfigCodec;
import ru.nikcalc.android.data.FileTextUtil;
import ru.nikcalc.android.data.FunctionCatalog;
import ru.nikcalc.android.data.ListRow;
import ru.nikcalc.android.data.ListStore;
import ru.nikcalc.android.data.SettingsStore;
import ru.nikcalc.android.engine.AppSettings;
import ru.nikcalc.android.engine.ConstantsUtil;
import ru.nikcalc.android.engine.EvalException;
import ru.nikcalc.android.engine.RowEvaluator;

public class ListsActivity extends Activity {
    private static final int REQ_OPEN_SL = 4101;
    private static final int REQ_SAVE_SL = 4102;
    private static final int REQ_EXPORT_TABLE = 4103;

    private List<ListRow> rows = new ArrayList<>();
    private final List<EditText> rowEdits = new ArrayList<>();
    private final List<CheckBox> rowChecks = new ArrayList<>();
    private final List<TextView> rowResults = new ArrayList<>();
    private LinearLayout rowsContainer;
    private LinearLayout actionsRow;
    private TextView listInfo;
    private int selectedRow = 0;
    private EditText lastFocusedEdit;
    private AppSettings settings;
    private Map<String, BigDecimal> constants;
    private ProgressDialog progressDialog;
    private volatile boolean cancelCompute = false;
    private Thread worker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lists);
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setTitle("Списки выражений");
            getActionBar().setSubtitle("Ссылки [1], [2], …");
        }
        rowsContainer = findViewById(R.id.rowsContainer);
        actionsRow = findViewById(R.id.listActions);
        listInfo = findViewById(R.id.listInfo);
        settings = SettingsStore.load(this);
        try { constants = ConstantsUtil.buildConstants(settings); } catch (EvalException ignored) {}
        String sl = savedInstanceState == null ? getIntent().getStringExtra("sl_text") : null;
        if (sl != null && !sl.trim().isEmpty()) {
            try {
                List<ListRow> parsed = ConfigCodec.parseSl(sl);
                if (!parsed.isEmpty()) rows = parsed;
                if (getIntent().getBooleanExtra("from_memory", false)) {
                    Toast.makeText(this, "Выражения из памяти загружены в список", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Не удалось разобрать список: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
        if (rows.isEmpty()) rows = ListStore.load(this);
        getIntent().removeExtra("sl_text");
        getIntent().removeExtra("from_memory");
        if (rows.isEmpty()) rows.add(new ListRow());
        buildActions();
        buildRows();
        ListStore.save(this, rows);
    }

    @Override
    protected void onResume() {
        super.onResume();
        settings = SettingsStore.load(this);
        try { constants = ConstantsUtil.buildConstants(settings); } catch (EvalException ignored) {}
        updateInfo();
    }

    @Override
    protected void onPause() {
        super.onPause();
        commitRowsFromViews();
        ListStore.save(this, rows);
    }

    @Override
    protected void onDestroy() {
        cancelCompute = true;
        if (progressDialog != null) {
            try { progressDialog.dismiss(); } catch (Exception ignored) {}
            progressDialog = null;
        }
        super.onDestroy();
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void buildActions() {
        actionsRow.removeAllViews();
        addAction("Вычислить всё", this::calculateAllAsync);
        addAction("Вычислить строку", this::calculateSelected);
        addAction("Добавить", this::addRow);
        addAction("Дублировать", this::duplicateSelected);
        addAction("Удалить", this::deleteSelected);
        addAction("Вверх", () -> moveSelected(-1));
        addAction("Вниз", () -> moveSelected(1));
        addAction("Функции", this::showFunctionsDialog);
        addAction("Файл", this::showFileMenu);
        addAction("Очистить", this::confirmClear);
    }

    private void addAction(String label, Runnable action) {
        Button b = UiUtil.button(this, label, R.drawable.bg_chip, R.color.primary, 13, true);
        b.setPadding(UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12), 0);
        LinearLayout.LayoutParams lp = UiUtil.chipParams(this);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        actionsRow.addView(b);
    }

    private void updateInfo() {
        int enabled = 0;
        for (ListRow r : rows) if (r.enabled) enabled++;
        listInfo.setText("Строк: " + rows.size() + " · включено: " + enabled + " · выбрана строка " + (selectedRow + 1)
                + ". Ссылки на строки — [1], [2]… // — примечание.");
    }

    private void buildRows() {
        rowsContainer.removeAllViews();
        rowEdits.clear();
        rowChecks.clear();
        rowResults.clear();
        lastFocusedEdit = null;
        if (selectedRow < 0) selectedRow = 0;
        if (selectedRow >= rows.size()) selectedRow = Math.max(0, rows.size() - 1);
        for (int index = 0; index < rows.size(); index++) {
            final int idx = index;
            final ListRow r = rows.get(index);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, UiUtil.dp(this, 4), 0, UiUtil.dp(this, 4));
            card.setLayoutParams(clp);

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView num = UiUtil.label(this, "#" + (index + 1), 13, R.color.text_secondary, true);
            num.setPadding(0, 0, UiUtil.dp(this, 6), 0);
            head.addView(num);
            CheckBox cb = new CheckBox(this);
            cb.setText("участвует");
            cb.setTextSize(11);
            cb.setTextColor(getColor(R.color.text_secondary));
            cb.setChecked(r.enabled);
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (idx < rows.size()) rows.get(idx).enabled = isChecked;
                updateInfo();
            });
            head.addView(cb);
            View spacer = new View(this);
            head.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            Button menu = UiUtil.button(this, "⋮", R.drawable.bg_chip, R.color.primary, 18, true);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(UiUtil.dp(this, 40), UiUtil.dp(this, 34));
            menu.setLayoutParams(mlp);
            menu.setOnClickListener(v -> {
                selectedRow = idx;
                showRowMenu(idx);
            });
            head.addView(menu);
            card.addView(head);

            EditText ed = new EditText(this);
            ed.setText(r.expression);
            ed.setHint("Выражение, например: [1]*2 + 100");
            ed.setHintTextColor(0xFF8A98A4);
            ed.setTextColor(getColor(R.color.text_primary));
            ed.setTextSize(15);
            ed.setTypeface(android.graphics.Typeface.MONOSPACE);
            ed.setBackgroundResource(R.drawable.bg_input);
            ed.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 10), UiUtil.dp(this, 10), UiUtil.dp(this, 10));
            ed.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            ed.setSingleLine(false);
            ed.setMinHeight(UiUtil.dp(this, 58));
            ed.setGravity(Gravity.TOP | Gravity.START);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            elp.setMargins(0, UiUtil.dp(this, 6), 0, 0);
            ed.setLayoutParams(elp);
            ed.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) { selectedRow = idx; lastFocusedEdit = ed; updateInfo(); }
            });
            ed.setOnClickListener(v -> { selectedRow = idx; lastFocusedEdit = ed; updateInfo(); });
            card.addView(ed);

            String resultText = r.result == null || r.result.isEmpty() ? "—" : r.result;
            TextView res = UiUtil.label(this, "= " + resultText, 16, R.color.primary, true);
            res.setTypeface(android.graphics.Typeface.MONOSPACE);
            res.setMaxLines(5);
            res.setPadding(0, UiUtil.dp(this, 6), 0, 0);
            if (resultText.startsWith("Ошибка")) res.setTextColor(getColor(R.color.danger));
            res.setOnClickListener(v -> { selectedRow = idx; updateInfo(); });
            card.addView(res);

            if (r.note != null && !r.note.isEmpty()) {
                TextView note = UiUtil.label(this, "// " + r.note, 11, R.color.text_secondary, false);
                note.setPadding(0, UiUtil.dp(this, 4), 0, 0);
                card.addView(note);
            }
            rowsContainer.addView(card);
            rowEdits.add(ed);
            rowChecks.add(cb);
            rowResults.add(res);
        }
        updateInfo();
    }

    private void commitRowsFromViews() {
        for (int i = 0; i < rowEdits.size() && i < rows.size(); i++) {
            rows.get(i).expression = rowEdits.get(i).getText().toString();
            rows.get(i).enabled = rowChecks.get(i).isChecked();
        }
    }

    private void persistAndRebuild() {
        ListStore.save(this, rows);
        buildRows();
    }

    private int validSelected() {
        if (rows.isEmpty()) return -1;
        if (selectedRow < 0) selectedRow = 0;
        if (selectedRow >= rows.size()) selectedRow = rows.size() - 1;
        return selectedRow;
    }

    private void addRow() {
        commitRowsFromViews();
        int pos = validSelected();
        int insertAt = pos < 0 ? rows.size() : Math.min(rows.size(), pos + 1);
        rows.add(insertAt, new ListRow());
        selectedRow = insertAt;
        persistAndRebuild();
    }

    private void duplicateSelected() {
        commitRowsFromViews();
        int pos = validSelected();
        if (pos < 0) return;
        ListRow src = rows.get(pos);
        rows.add(pos + 1, new ListRow(src.expression, src.result, src.note, src.enabled));
        selectedRow = pos + 1;
        persistAndRebuild();
    }

    private void deleteSelected() {
        commitRowsFromViews();
        final int pos = validSelected();
        if (pos < 0) return;
        if (rows.size() == 1) {
            rows.set(0, new ListRow());
            persistAndRebuild();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Удалить строку " + (pos + 1) + "?")
                .setMessage(rows.get(pos).expression)
                .setPositiveButton("Удалить", (d, w) -> {
                    rows.remove(pos);
                    if (selectedRow >= rows.size()) selectedRow = rows.size() - 1;
                    persistAndRebuild();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void moveSelected(int delta) {
        commitRowsFromViews();
        int pos = validSelected();
        if (pos < 0) return;
        int to = pos + delta;
        if (to < 0 || to >= rows.size()) return;
        ListRow row = rows.remove(pos);
        rows.add(to, row);
        selectedRow = to;
        persistAndRebuild();
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("Очистить список?")
                .setMessage("Все строки будут заменены пустым списком.")
                .setPositiveButton("Очистить", (d, w) -> {
                    rows = new ArrayList<>();
                    for (int i = 0; i < 5; i++) rows.add(new ListRow());
                    selectedRow = 0;
                    persistAndRebuild();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showRowMenu(int index) {
        if (index < 0 || index >= rows.size()) return;
        commitRowsFromViews();
        final int pos = index;
        String[] options = {"Примечание…", "Задать значение…", "Вычислить строку", "Дублировать", "Удалить", "Переместить вверх", "Переместить вниз"};
        new AlertDialog.Builder(this)
                .setTitle("Строка " + (pos + 1))
                .setItems(options, (d, which) -> {
                    selectedRow = pos;
                    switch (which) {
                        case 0: editNote(pos); break;
                        case 1: editValue(pos); break;
                        case 2: calculateSelected(); break;
                        case 3: duplicateSelected(); break;
                        case 4: deleteSelected(); break;
                        case 5: moveSelected(-1); break;
                        case 6: moveSelected(1); break;
                    }
                })
                .show();
    }

    private void editNote(int pos) {
        if (pos < 0 || pos >= rows.size()) return;
        EditText e = dialogEdit("Примечание", rows.get(pos).note);
        new AlertDialog.Builder(this)
                .setTitle("Примечание к строке " + (pos + 1))
                .setView(e)
                .setPositiveButton("Сохранить", (d, w) -> {
                    rows.get(pos).note = e.getText().toString().trim();
                    persistAndRebuild();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void editValue(int pos) {
        if (pos < 0 || pos >= rows.size()) return;
        EditText e = dialogEdit("Результат строки", rows.get(pos).result);
        new AlertDialog.Builder(this)
                .setTitle("Значение строки " + (pos + 1))
                .setMessage("Если строка отключена, это значение используется в ссылках [N].")
                .setView(e)
                .setPositiveButton("Сохранить", (d, w) -> {
                    rows.get(pos).result = e.getText().toString().trim();
                    persistAndRebuild();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private EditText dialogEdit(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(15);
        e.setSingleLine(true);
        e.setBackgroundResource(R.drawable.bg_input);
        e.setTextColor(getColor(R.color.text_primary));
        e.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 10), UiUtil.dp(this, 10), UiUtil.dp(this, 10));
        return e;
    }

    private void showFunctionsDialog() {
        EditText target = lastFocusedEdit;
        if (target == null) {
            int pos = validSelected();
            target = pos >= 0 && pos < rowEdits.size() ? rowEdits.get(pos) : null;
        }
        if (target == null) return;
        final EditText edit = target;
        new AlertDialog.Builder(this)
                .setTitle("Вставить функцию")
                .setItems(FunctionCatalog.DESCRIPTIONS, (d, which) -> {
                    String ins;
                    if (which < FunctionCatalog.FUNCTIONS.length) ins = FunctionCatalog.FUNCTIONS[which] + "(";
                    else if (which == FunctionCatalog.FUNCTIONS.length) ins = "^";
                    else ins = "!";
                    insertInto(edit, ins);
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void insertInto(EditText edit, String text) {
        int start = Math.max(0, edit.getSelectionStart());
        int end = Math.max(0, edit.getSelectionEnd());
        String cur = edit.getText().toString();
        if (start > end) { int t = start; start = end; end = t; }
        if (start > cur.length()) start = cur.length();
        if (end > cur.length()) end = cur.length();
        String next = cur.substring(0, start) + text + cur.substring(end);
        edit.setText(next);
        edit.setSelection(Math.min(next.length(), start + text.length()));
        edit.requestFocus();
    }

    private void calculateSelected() {
        commitRowsFromViews();
        int pos = validSelected();
        if (pos < 0) { showError("Нет строк"); return; }
        List<String> expressions = new ArrayList<>();
        List<Boolean> enabled = new ArrayList<>();
        List<String> results = new ArrayList<>();
        for (ListRow r : rows) {
            expressions.add(r.expression);
            enabled.add(r.enabled);
            results.add(r.result);
        }
        AppSettings s = SettingsStore.load(this);
        Map<String, BigDecimal> c;
        try { c = ConstantsUtil.buildConstants(s); }
        catch (EvalException e) { showError(e.getMessage()); return; }
        try {
            String value = RowEvaluator.calculateOne(pos, expressions, enabled, results, s, c);
            rows.get(pos).result = value;
            persistAndRebuild();
            Toast.makeText(this, "Строка " + (pos + 1) + " вычислена", Toast.LENGTH_SHORT).show();
        } catch (EvalException e) {
            showError("Строка " + (pos + 1) + ": " + e.getMessage());
        }
    }

    private void calculateAllAsync() {
        commitRowsFromViews();
        if (progressDialog != null && progressDialog.isShowing()) return;
        boolean any = false;
        for (ListRow r : rows) if (r.enabled) { any = true; break; }
        if (!any) { showError("Нет включённых строк"); return; }
        final List<String> expressions = new ArrayList<>();
        final List<Boolean> enabled = new ArrayList<>();
        final List<String> results = new ArrayList<>();
        for (ListRow r : rows) {
            expressions.add(r.expression);
            enabled.add(r.enabled);
            results.add(r.result);
        }
        final AppSettings s = SettingsStore.load(this);
        final Map<String, BigDecimal> c;
        try { c = ConstantsUtil.buildConstants(s); }
        catch (EvalException e) { showError(e.getMessage()); return; }
        cancelCompute = false;
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Вычисление списка выражений…");
        pd.setCancelable(false);
        pd.setButton(DialogInterface.BUTTON_NEGATIVE, "Стоп", (DialogInterface.OnClickListener) null);
        pd.show();
        try {
            pd.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v -> cancelCompute = true);
        } catch (Exception ignored) {}
        progressDialog = pd;
        worker = new Thread(() -> {
            try {
                final List<String> computed = RowEvaluator.calculateAll(expressions, enabled, results, s, c, () -> cancelCompute);
                runOnUiThread(() -> finishCalculateAll(computed, false));
            } catch (RowEvaluator.CancelledException e) {
                runOnUiThread(() -> finishCalculateAll(null, true));
            } catch (Exception e) {
                runOnUiThread(() -> finishCalculateAll(null, true));
            }
        }, "nik-list-calc");
        worker.start();
    }

    private void finishCalculateAll(List<String> computed, boolean cancelled) {
        if (progressDialog != null) {
            try { progressDialog.dismiss(); } catch (Exception ignored) {}
            progressDialog = null;
        }
        if (isFinishing() || isDestroyed()) return;
        if (cancelled || computed == null) {
            Toast.makeText(this, "Вычисление остановлено", Toast.LENGTH_SHORT).show();
            return;
        }
        if (computed.size() != rows.size()) {
            // Rows changed while the dialog was displayed: do not apply stale results.
            Toast.makeText(this, "Список изменился во время вычисления", Toast.LENGTH_SHORT).show();
            return;
        }
        for (int i = 0; i < rows.size(); i++) rows.get(i).result = computed.get(i);
        persistAndRebuild();
        Toast.makeText(this, "Список вычислен", Toast.LENGTH_SHORT).show();
    }

    private void showFileMenu() {
        String[] options = {"Открыть .sl…", "Сохранить .sl…", "Оформить в таблицу…"};
        new AlertDialog.Builder(this)
                .setTitle("Файл")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("*/*");
                        startActivityForResult(i, REQ_OPEN_SL);
                    } else if (which == 1) {
                        commitRowsFromViews();
                        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("application/octet-stream");
                        i.putExtra(Intent.EXTRA_TITLE, "nik-list.sl");
                        startActivityForResult(i, REQ_SAVE_SL);
                    } else {
                        commitRowsFromViews();
                        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("text/plain");
                        i.putExtra(Intent.EXTRA_TITLE, "nik-list.txt");
                        startActivityForResult(i, REQ_EXPORT_TABLE);
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (requestCode == REQ_OPEN_SL) {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) throw new Exception("Не удалось открыть файл");
                String text = FileTextUtil.readAll(in);
                List<ListRow> parsed = ConfigCodec.parseSl(text);
                if (parsed.isEmpty()) {
                    Toast.makeText(this, "В файле не найдено строк выражений", Toast.LENGTH_LONG).show();
                    return;
                }
                rows = parsed;
                selectedRow = 0;
                persistAndRebuild();
                Toast.makeText(this, "Загружено строк: " + rows.size(), Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQ_SAVE_SL) {
                commitRowsFromViews();
                String text = ConfigCodec.toSl(rows);
                OutputStream out = getContentResolver().openOutputStream(uri, "wt");
                if (out == null) throw new Exception("Не удалось записать файл");
                FileTextUtil.writeText(out, text, FileTextUtil.windows1251());
                Toast.makeText(this, "Список сохранён", Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQ_EXPORT_TABLE) {
                commitRowsFromViews();
                String text = ConfigCodec.toTable(rows);
                OutputStream out = getContentResolver().openOutputStream(uri, "wt");
                if (out == null) throw new Exception("Не удалось записать файл");
                FileTextUtil.writeText(out, text, StandardCharsets.UTF_8);
                Toast.makeText(this, "Таблица сохранена", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            showError("Ошибка файла: " + e.getMessage());
        }
    }

    private void showError(String message) {
        new AlertDialog.Builder(this)
                .setTitle("Списки выражений")
                .setMessage(message == null ? "Ошибка" : message)
                .setPositiveButton("Закрыть", null)
                .show();
    }
}
