package ru.nikcalc.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ru.nikcalc.android.data.FormulaRepository;
import ru.nikcalc.android.data.FunctionCatalog;
import ru.nikcalc.android.data.HistoryStore;
import ru.nikcalc.android.data.LiteratureRepository;
import ru.nikcalc.android.data.MemoryItem;
import ru.nikcalc.android.data.SettingsStore;
import ru.nikcalc.android.engine.AngleMode;
import ru.nikcalc.android.engine.AppSettings;
import ru.nikcalc.android.engine.BuiltinEngine;
import ru.nikcalc.android.engine.CalcResult;
import ru.nikcalc.android.engine.ConstantsUtil;
import ru.nikcalc.android.engine.EvalEngine;
import ru.nikcalc.android.engine.EvalException;
import ru.nikcalc.android.engine.Formula;
import ru.nikcalc.android.engine.NumberFormatUtil;

public class MainActivity extends Activity {
    private AppSettings settings;
    private Map<String, BigDecimal> constants;
    private FormulaRepository repo;
    private LiteratureRepository literature;
    private Formula selectedFormula;
    private int selectedCode = 0;

    private EditText expressionInput;
    private TextView resultValue;
    private TextView resultDetail;
    private TextView angleChip;
    private LinearLayout selectedCalcCard;
    private TextView selectedCalcTitle;
    private TextView selectedCalcPath;
    private ImageView selectedCalcImage;
    private TextView selectedCalcHint;
    private LinearLayout historyList;
    private LinearLayout sciRow;
    private GridLayout keypadGrid;
    private HorizontalScrollView sciScroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        repo = FormulaRepository.get(this);
        literature = LiteratureRepository.get(this);
        if (getActionBar() != null) {
            getActionBar().setTitle("НИК");
            getActionBar().setSubtitle("Инженерный калькулятор · 115 расчётов");
        }
        settings = SettingsStore.load(this);
        try {
            constants = ConstantsUtil.buildConstants(settings);
        } catch (EvalException e) {
            settings = new AppSettings();
            try { constants = ConstantsUtil.buildConstants(settings); } catch (EvalException ignored) {}
            Toast.makeText(this, "Настройки сброшены: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
        selectedCode = SettingsStore.selectedCode(this);
        selectedFormula = selectedCode == 0 ? null : repo.byCode(selectedCode);

        expressionInput = findViewById(R.id.expressionInput);
        resultValue = findViewById(R.id.resultValue);
        resultDetail = findViewById(R.id.resultDetail);
        angleChip = findViewById(R.id.angleChip);
        selectedCalcCard = findViewById(R.id.selectedCalcCard);
        selectedCalcTitle = findViewById(R.id.selectedCalcTitle);
        selectedCalcPath = findViewById(R.id.selectedCalcPath);
        selectedCalcImage = findViewById(R.id.selectedCalcImage);
        selectedCalcHint = findViewById(R.id.selectedCalcHint);
        historyList = findViewById(R.id.historyList);
        sciRow = findViewById(R.id.sciRow);
        keypadGrid = findViewById(R.id.keypadGrid);
        sciScroll = findViewById(R.id.sciScroll);

        expressionInput.setSingleLine(true);
        expressionInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        expressionInput.setRawInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        expressionInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                performCalculation();
                return true;
            }
            return false;
        });
        angleChip.setOnClickListener(v -> cycleAngleMode());
        findViewById(R.id.btnEvaluate).setOnClickListener(v -> performCalculation());
        findViewById(R.id.btnClearExpression).setOnClickListener(v -> clearExpression());
        findViewById(R.id.btnOpenFormulas).setOnClickListener(v -> startActivity(new Intent(this, FormulasActivity.class)));
        findViewById(R.id.btnOpenMemory).setOnClickListener(v -> startActivity(new Intent(this, MemoryActivity.class)));
        findViewById(R.id.btnOpenLists).setOnClickListener(v -> startActivity(new Intent(this, ListsActivity.class)));
        findViewById(R.id.btnHistoryAll).setOnClickListener(v -> startActivity(new Intent(this, MemoryActivity.class)));
        findViewById(R.id.footerAttribution).setOnClickListener(v -> startActivity(new Intent(this, AboutActivity.class)));
        findViewById(R.id.btnOpenSelected).setOnClickListener(v -> {
            if (selectedFormula != null) {
                Intent i = new Intent(this, FormulaDetailActivity.class);
                i.putExtra("code", selectedFormula.code);
                i.putExtra("fill_expression", expressionInput.getText().toString());
                startActivity(i);
            }
        });
        findViewById(R.id.btnClearSelected).setOnClickListener(v -> {
            selectedCode = 0;
            selectedFormula = null;
            SettingsStore.setSelectedCode(this, 0);
            updateSelectedCard();
        });

        buildKeyboard();
        updateSelectedCard();
        applySettingsToUi();
        handleIntent(getIntent());
        refreshHistory();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppSettings loaded = SettingsStore.load(this);
        this.settings = loaded;
        try {
            constants = ConstantsUtil.buildConstants(loaded);
        } catch (EvalException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
        }
        applySettingsToUi();
        refreshHistory();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if (intent.hasExtra("insert_text")) {
            String text = intent.getStringExtra("insert_text");
            if (text != null) insertAtCursor(text);
        }
        if (intent.hasExtra("selected_code")) {
            selectFormula(intent.getIntExtra("selected_code", 0));
        }
        if (intent.hasExtra("expression")) {
            String expr = intent.getStringExtra("expression");
            if (expr != null) {
                expressionInput.setText(expr);
                expressionInput.setSelection(expr.length());
            }
        }
        if (intent.getBooleanExtra("auto_calculate", false)) {
            expressionInput.post(this::performCalculation);
        }
        // consume extras to avoid re-applying them after configuration changes
        intent.removeExtra("insert_text");
        intent.removeExtra("selected_code");
        intent.removeExtra("expression");
        intent.removeExtra("auto_calculate");
    }

    private void selectFormula(int code) {
        Formula f = code == 0 ? null : repo.byCode(code);
        selectedFormula = f;
        selectedCode = f == null ? 0 : code;
        SettingsStore.setSelectedCode(this, selectedCode);
        updateSelectedCard();
    }

    private void updateSelectedCard() {
        if (selectedFormula == null) {
            selectedCalcCard.setVisibility(View.GONE);
            return;
        }
        selectedCalcCard.setVisibility(View.VISIBLE);
        selectedCalcTitle.setText(selectedFormula.title);
        selectedCalcPath.setText(selectedFormula.path);
        String hint;
        if (selectedFormula.code == 5001 || selectedFormula.code == 5002) {
            hint = "Введите уровни шума в одной или нескольких парах скобок. Внутри одной пары значения можно разделить пробелами. Для 5001 применяются поправки шумомера из настроек.";
        } else if (selectedFormula.code == 50301) {
            hint = "Введите слагаемые в формате [чч:мм:сс]; для вычитания используйте [-чч:мм:сс]. Можно добавить сколько угодно слагаемых.";
        } else {
            StringBuilder sb = new StringBuilder("Введите ").append(selectedFormula.inputCount).append(" значения в квадратных скобках:");
            for (int i = 0; i < selectedFormula.inputs.size(); i++) {
                sb.append("\n[ ").append(i + 1).append(" ] ").append(selectedFormula.inputs.get(i));
            }
            hint = sb.toString();
        }
        selectedCalcHint.setText(hint);
        if (selectedFormula.picture != null && !selectedFormula.picture.isEmpty()) {
            try (InputStream in = getAssets().open("pict/" + selectedFormula.picture + ".jpg")) {
                Bitmap bm = BitmapFactory.decodeStream(in);
                selectedCalcImage.setImageBitmap(bm);
                selectedCalcImage.setVisibility(bm == null ? View.GONE : View.VISIBLE);
            } catch (Exception e) {
                selectedCalcImage.setVisibility(View.GONE);
            }
        } else {
            selectedCalcImage.setVisibility(View.GONE);
        }
    }

    private void applySettingsToUi() {
        angleChip.setText(settings.angleMode.displayName);
        int vis = settings.showKeypad ? View.VISIBLE : View.GONE;
        keypadGrid.setVisibility(vis);
        sciScroll.setVisibility(vis);
    }

    private void cycleAngleMode() {
        if (settings.angleMode == AngleMode.DEG) settings.angleMode = AngleMode.RAD;
        else if (settings.angleMode == AngleMode.RAD) settings.angleMode = AngleMode.GRAD;
        else settings.angleMode = AngleMode.DEG;
        try { constants = ConstantsUtil.buildConstants(settings); } catch (EvalException ignored) {}
        SettingsStore.save(this, settings);
        applySettingsToUi();
        Toast.makeText(this, "Единицы углов: " + settings.angleMode.displayName, Toast.LENGTH_SHORT).show();
    }

    private void buildKeyboard() {
        keypadGrid.removeAllViews();
        String[][] keys = {
                {"C", "⌫", "(", ")"},
                {"7", "8", "9", "÷"},
                {"4", "5", "6", "×"},
                {"1", "2", "3", "−"},
                {"0", ",", ".", "+"},
                {"π", "e", "^", "="}
        };
        for (int r = 0; r < keys.length; r++) {
            for (int c = 0; c < 4; c++) {
                String label = keys[r][c];
                Button b;
                if ("C".equals(label) || "⌫".equals(label)) {
                    b = UiUtil.button(this, label, R.drawable.bg_button_secondary, R.color.primary, 17, true);
                } else if ("=".equals(label)) {
                    b = UiUtil.button(this, label, R.drawable.bg_key_equal, R.color.text_primary, 22, true);
                } else if ("÷".equals(label) || "×".equals(label) || "−".equals(label) || "+".equals(label) || "^".equals(label)) {
                    b = UiUtil.button(this, label, R.drawable.bg_key_op, R.color.primary, 21, true);
                } else {
                    b = UiUtil.button(this, label, R.drawable.bg_key, R.color.text_primary, 20, false);
                }
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                        GridLayout.spec(GridLayout.UNDEFINED),
                        GridLayout.spec(GridLayout.UNDEFINED, 1f));
                lp.width = 0;
                lp.height = UiUtil.dp(this, 50);
                lp.setMargins(UiUtil.dp(this, 3), UiUtil.dp(this, 3), UiUtil.dp(this, 3), UiUtil.dp(this, 3));
                b.setLayoutParams(lp);
                final String lab = label;
                b.setOnClickListener(v -> onKey(lab));
                keypadGrid.addView(b);
            }
        }
        sciRow.removeAllViews();
        String[][] chips = {
                {"sin", "sin("}, {"cos", "cos("}, {"tg", "tg("}, {"ctg", "ctg("},
                {"arcsin", "arcsin("}, {"arccos", "arccos("}, {"arctg", "arctg("}, {"arcctg", "arcctg("},
                {"sh", "sh("}, {"ch", "ch("}, {"tgh", "tgh("}, {"ctgh", "ctgh("},
                {"ln", "ln("}, {"lg", "lg("}, {"exp", "exp("}, {"abs", "abs("},
                {"sec", "sec("}, {"cosec", "cosec("}, {"F(", "F("}, {"D(", "D("},
                {"^", "^"}, {"!", "!"}, {"π", "pi"}
        };
        for (String[] ch : chips) {
            Button b = UiUtil.button(this, ch[0], R.drawable.bg_chip, R.color.primary, 13, true);
            b.setPadding(UiUtil.dp(this, 10), 0, UiUtil.dp(this, 10), 0);
            b.setLayoutParams(UiUtil.chipParams(this));
            final String ins = ch[1];
            b.setOnClickListener(v -> insertAtCursor(ins));
            sciRow.addView(b);
        }
    }

    private void onKey(String label) {
        switch (label) {
            case "C": clearExpression(); break;
            case "⌫": backspace(); break;
            case "=": performCalculation(); break;
            case "÷": insertAtCursor("/"); break;
            case "×": insertAtCursor("*"); break;
            case "−": insertAtCursor("-"); break;
            case "π": insertAtCursor("pi"); break;
            default: insertAtCursor(label);
        }
    }

    private void insertAtCursor(String text) {
        String cur = expressionInput.getText().toString();
        int start = Math.max(0, expressionInput.getSelectionStart());
        int end = Math.max(0, expressionInput.getSelectionEnd());
        if (start > end) { int t = start; start = end; end = t; }
        if (start > cur.length()) start = cur.length();
        if (end > cur.length()) end = cur.length();
        String next = cur.substring(0, start) + text + cur.substring(end);
        expressionInput.setText(next);
        expressionInput.setSelection(Math.min(next.length(), start + text.length()));
    }

    private void backspace() {
        String cur = expressionInput.getText().toString();
        int start = Math.max(0, expressionInput.getSelectionStart());
        int end = Math.max(0, expressionInput.getSelectionEnd());
        if (start == end) {
            if (start == 0) return;
            start--;
        }
        if (start > end) { int t = start; start = end; end = t; }
        String next = cur.substring(0, start) + cur.substring(end);
        expressionInput.setText(next);
        expressionInput.setSelection(start);
    }

    private void clearExpression() {
        expressionInput.setText("");
        resultValue.setText("—");
        resultValue.setTextColor(getColor(R.color.primary));
        resultDetail.setText("");
    }

    private String stripComment(String s) {
        int i = s.indexOf("//");
        return i >= 0 ? s.substring(0, i) : s;
    }

    private List<String> extractBracketArgs(String s) throws EvalException {
        List<String> args = new ArrayList<>();
        int i = 0;
        while (true) {
            int start = s.indexOf('[', i);
            if (start < 0) break;
            int end = s.indexOf(']', start + 1);
            if (end < 0) throw new EvalException("Не закрыта квадратная скобка");
            args.add(s.substring(start + 1, end));
            i = end + 1;
        }
        return args;
    }

    private void performCalculation() {
        String raw = expressionInput.getText().toString();
        if (raw.trim().isEmpty()) {
            Toast.makeText(this, "Введите выражение", Toast.LENGTH_SHORT).show();
            return;
        }
        String eval = stripComment(raw).trim();
        try {
            if (selectedFormula != null) {
                List<String> args = extractBracketArgs(eval);
                if (!args.isEmpty()) {
                    CalcResult cr = BuiltinEngine.calculate(selectedFormula, args, settings, constants);
                    String out = cr.number != null ? NumberFormatUtil.format(cr.number, settings) : cr.text;
                    showResult(out, selectedFormula.resultLabel);
                    HistoryStore.add(this, raw.trim(), out, selectedFormula.title, selectedFormula.code, settings.memoryLimit);
                    refreshHistory();
                    return;
                }
            }
            if (eval.indexOf('[') >= 0 || eval.indexOf(']') >= 0) {
                if (selectedFormula == null) throw new EvalException("Выберите расчёт кнопкой «Формулы» или уберите квадратные скобки");
                throw new EvalException("Проверьте квадратные скобки");
            }
            BigDecimal value = EvalEngine.evaluate(eval, settings.angleMode, null, constants);
            String out = NumberFormatUtil.format(value, settings);
            showResult(out, "Обычный расчёт");
            HistoryStore.add(this, raw.trim(), out, "", 0, settings.memoryLimit);
            refreshHistory();
        } catch (EvalException e) {
            showError(e.getMessage());
        } catch (Exception e) {
            showError("Ошибка вычисления");
        }
    }

    private void showResult(String value, String detail) {
        resultValue.setTextColor(getColor(R.color.primary));
        resultValue.setText(value);
        String d = detail == null ? "" : detail;
        d = d + " · " + settings.angleMode.displayName + " · " + settings.accuracy + " зн.";
        resultDetail.setText(d);
    }

    private void showError(String message) {
        resultValue.setTextColor(getColor(R.color.danger));
        resultValue.setText(message == null ? "Ошибка" : message);
        resultDetail.setText("Вычисление не выполнено");
    }

    private void refreshHistory() {
        historyList.removeAllViews();
        List<MemoryItem> items = HistoryStore.load(this);
        if (items.isEmpty()) {
            TextView tv = UiUtil.label(this, "Пока нет вычислений. Результаты появятся здесь.", 13, R.color.text_secondary, false);
            tv.setPadding(UiUtil.dp(this, 4), UiUtil.dp(this, 10), UiUtil.dp(this, 4), UiUtil.dp(this, 6));
            historyList.addView(tv);
            return;
        }
        int from = Math.max(0, items.size() - 5);
        for (int i = items.size() - 1; i >= from; i--) {
            final MemoryItem item = items.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(UiUtil.dp(this, 4), UiUtil.dp(this, 8), UiUtil.dp(this, 4), UiUtil.dp(this, 8));
            row.setClickable(true);
            row.setBackgroundResource(R.drawable.bg_input);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, UiUtil.dp(this, 4), 0, 0);
            row.setLayoutParams(rlp);
            TextView expr = UiUtil.label(this, item.expression, 12, R.color.text_secondary, false);
            expr.setTypeface(Typeface.MONOSPACE);
            expr.setMaxLines(2);
            row.addView(expr);
            TextView res = UiUtil.label(this, "= " + item.result, 18, R.color.primary, true);
            res.setTypeface(Typeface.MONOSPACE);
            row.addView(res);
            if (item.note != null && !item.note.isEmpty()) {
                TextView note = UiUtil.label(this, item.note, 11, R.color.text_secondary, false);
                row.addView(note);
            }
            row.setOnClickListener(v -> showHistoryOptions(item));
            historyList.addView(row);
        }
    }

    private void showHistoryOptions(MemoryItem item) {
        String[] options = {"Вставить выражение", "Вставить результат", "Открыть память"};
        new AlertDialog.Builder(this)
                .setTitle(item.expression)
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        if (item.calcCode > 0) selectFormula(item.calcCode);
                        insertAtCursor(item.expression);
                    } else if (which == 1) insertAtCursor(item.result);
                    else startActivity(new Intent(this, MemoryActivity.class));
                })
                .show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_memory) { startActivity(new Intent(this, MemoryActivity.class)); return true; }
        if (id == R.id.menu_lists) { startActivity(new Intent(this, ListsActivity.class)); return true; }
        if (id == R.id.menu_settings) { startActivity(new Intent(this, SettingsActivity.class)); return true; }
        if (id == R.id.menu_book) { startReference("book"); return true; }
        if (id == R.id.menu_encyclopedia) { startReference("encyclopedia"); return true; }
        if (id == R.id.menu_functions) { showFunctionsDialog(); return true; }
        if (id == R.id.menu_help) { startActivity(new Intent(this, HelpActivity.class)); return true; }
        if (id == R.id.menu_about) { startActivity(new Intent(this, AboutActivity.class)); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void startReference(String section) {
        Intent i = new Intent(this, ReferenceActivity.class);
        i.putExtra("section", section);
        startActivity(i);
    }

    private void showFunctionsDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Функции калькулятора")
                .setItems(FunctionCatalog.DESCRIPTIONS, (d, which) -> {
                    if (which < FunctionCatalog.FUNCTIONS.length) {
                        insertAtCursor(FunctionCatalog.FUNCTIONS[which] + "(");
                    } else if (which == FunctionCatalog.FUNCTIONS.length) {
                        insertAtCursor("^");
                    } else {
                        insertAtCursor("!");
                    }
                })
                .setPositiveButton("Закрыть", null)
                .show();
    }
}
