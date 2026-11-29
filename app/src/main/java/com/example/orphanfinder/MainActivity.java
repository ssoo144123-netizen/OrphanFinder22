package com.example.orphanfinder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1;

    private static class Item {
        final File file;
        final String label;
        final long size;

        Item(File file, String label, long size) {
            this.file = file;
            this.label = label;
            this.size = size;
        }

        @Override
        public String toString() {
            return label + "  —  " + formatSize(size);
        }
    }

    private final List<Item> allItems = new ArrayList<>();
    private final List<Item> visibleItems = new ArrayList<>();
    private final Set<String> selectedPaths = new HashSet<>();

    private TextView status;
    private EditText search;
    private ListView list;
    private ArrayAdapter<Item> adapter;
    private Button scanBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);

        scanBtn = new Button(this);
        scanBtn.setText("اسکن پوشه‌های باقیمانده");
        root.addView(scanBtn);

        search = new EditText(this);
        search.setHint("جستجو در نام پوشه...");
        search.setSingleLine(true);
        root.addView(search);

        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 16, 0, 16);
        root.addView(status);

        list = new ListView(this);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_multiple_choice, visibleItems);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        Button deleteBtn = new Button(this);
        deleteBtn.setText("حذف موارد انتخاب‌شده");
        root.addView(deleteBtn);

        setContentView(root);

        scanBtn.setOnClickListener(v -> {
            if (hasPermissions()) {
                scan();
            } else {
                requestPermissions(new String[]{
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERMS);
            }
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { applyFilter(); }
        });

        list.setOnItemClickListener((parent, view, position, id) -> {
            String path = visibleItems.get(position).file.getAbsolutePath();
            if (list.isItemChecked(position)) {
                selectedPaths.add(path);
            } else {
                selectedPaths.remove(path);
            }
            updateStatus();
        });

        list.setOnItemLongClickListener((parent, view, position, id) -> {
            File f = visibleItems.get(position).file;
            openFolder(f, f);
            return true;
        });

        deleteBtn.setOnClickListener(v -> confirmDelete());
    }

    private boolean hasPermissions() {
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED
            && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_PERMS) {
            if (hasPermissions()) {
                scan();
            } else {
                Toast.makeText(this, "مجوز داده نشد", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void scan() {
        scanBtn.setEnabled(false);
        status.setText("در حال اسکن و محاسبه حجم...");

        new Thread(() -> {
            List<Item> found = new ArrayList<>();
            File root = Environment.getExternalStorageDirectory();
            File[] dirs = {new File(root, "Android/data"), new File(root, "Android/obb")};

            for (File dir : dirs) {
                File[] children = dir.listFiles();
                if (children == null) continue;
                for (File child : children) {
                    String name = child.getName();
                    if (!child.isDirectory() || !name.contains(".")) continue;
                    if (!isInstalled(name)) {
                        found.add(new Item(child, dir.getName() + "/" + name, folderSize(child)));
                    }
                }
            }

            runOnUiThread(() -> {
                allItems.clear();
                allItems.addAll(found);
                selectedPaths.clear();
                scanBtn.setEnabled(true);
                applyFilter();
            });
        }).start();
    }

    private void applyFilter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);

        visibleItems.clear();
        for (Item it : allItems) {
            if (q.isEmpty() || it.label.toLowerCase(Locale.ROOT).contains(q)) {
                visibleItems.add(it);
            }
        }

        adapter.notifyDataSetChanged();
        list.clearChoices();
        for (int i = 0; i < visibleItems.size(); i++) {
            list.setItemChecked(i, selectedPaths.contains(visibleItems.get(i).file.getAbsolutePath()));
        }
        updateStatus();
    }

    private void updateStatus() {
        if (allItems.isEmpty()) {
            status.setText("موردی پیدا نشد");
            return;
        }
        long total = 0;
        for (Item it : allItems) total += it.size;
        status.setText(allItems.size() + " پوشه باقیمانده (نمایش " + visibleItems.size()
                + ") | انتخاب‌شده: " + selectedPaths.size()
                + " | حجم کل: " + formatSize(total)
                + "\nبا نگه‌داشتن انگشت روی یک مورد، داخلش را ببینید");
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void openFolder(final File dir, final File top) {
        File[] kids = dir.listFiles();
        final List<File> entries = new ArrayList<>();
        if (kids != null) {
            for (File k : kids) entries.add(k);
        }
        Collections.sort(entries, (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });

        final boolean canGoUp = !dir.equals(top);
        final int offset = canGoUp ? 1 : 0;

        List<String> names = new ArrayList<>();
        if (canGoUp) names.add("⬆ بالا");
        for (File e : entries) {
            if (e.isDirectory()) {
                names.add("📁 " + e.getName());
            } else {
                names.add("📄 " + e.getName() + "  —  " + formatSize(e.length()));
            }
        }

        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(dir.getName());
        if (names.isEmpty()) {
            b.setMessage("این پوشه خالی است");
        } else {
            b.setItems(names.toArray(new String[0]), (d, which) -> {
                if (canGoUp && which == 0) {
                    openFolder(dir.getParentFile(), top);
                    return;
                }
                File target = entries.get(which - offset);
                if (target.isDirectory()) {
                    openFolder(target, top);
                } else {
                    Toast.makeText(MainActivity.this,
                            "این یک فایل است: " + target.getName(), Toast.LENGTH_SHORT).show();
                }
            });
        }
        b.setNegativeButton("بستن", null).show();
    }

    private void confirmDelete() {
        final List<Item> selected = new ArrayList<>();
        for (Item it : allItems) {
            if (selectedPaths.contains(it.file.getAbsolutePath())) selected.add(it);
        }
        if (selected.isEmpty()) {
            Toast.makeText(this, "چیزی انتخاب نشده", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("تأیید حذف")
                .setMessage(selected.size() + " پوشه حذف شود؟ این کار برگشت‌پذیر نیست.")
                .setPositiveButton("حذف", (d, w) -> deleteAll(selected))
                .setNegativeButton("انصراف", null)
                .show();
    }

    private void deleteAll(List<Item> items) {
        scanBtn.setEnabled(false);
        status.setText("در حال حذف...");

        new Thread(() -> {
            int ok = 0;
            for (Item it : items) {
                if (deleteRecursive(it.file)) ok++;
            }
            final int deleted = ok;
            runOnUiThread(() -> {
                Toast.makeText(this, deleted + " مورد حذف شد", Toast.LENGTH_LONG).show();
                scan();
            });
        }).start();
    }

    private boolean deleteRecursive(File f) {
        boolean success = true;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    success &= deleteRecursive(c);
                }
            }
        }
        return f.delete() && success;
    }

    private static long folderSize(File f) {
        if (f.isFile()) return f.length();
        long total = 0;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) total += folderSize(c);
        }
        return total;
    }

    static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        String[] units = {"KB", "MB", "GB", "TB"};
        double v = bytes;
        int i = -1;
        while (v >= 1024 && i < units.length - 1) {
            v /= 1024;
            i++;
        }
        return String.format(Locale.US, "%.1f %s", v, units[i]);
    }
}
