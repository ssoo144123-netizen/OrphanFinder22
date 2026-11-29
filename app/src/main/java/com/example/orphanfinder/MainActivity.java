package com.example.orphanfinder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1;

    private final List<File> orphans = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private TextView status;
    private ListView list;
    private ArrayAdapter<String> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);

        Button scanBtn = new Button(this);
        scanBtn.setText("اسکن پوشه‌های باقیمانده");
        root.addView(scanBtn);

        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 16, 0, 16);
        root.addView(status);

        list = new ListView(this);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_multiple_choice, labels);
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
        orphans.clear();
        labels.clear();

        File root = Environment.getExternalStorageDirectory();
        File[] dirs = {new File(root, "Android/data"), new File(root, "Android/obb")};

        for (File dir : dirs) {
            File[] children = dir.listFiles();
            if (children == null) continue;
            for (File child : children) {
                String name = child.getName();
                // فقط پوشه‌هایی که شبیه نام پکیج هستند (مثلاً com.example.app)
                if (!child.isDirectory() || !name.contains(".")) continue;
                if (!isInstalled(name)) {
                    orphans.add(child);
                    labels.add(dir.getName() + "/" + name);
                }
            }
        }

        adapter.notifyDataSetChanged();
        list.clearChoices();
        status.setText(orphans.isEmpty()
                ? "موردی پیدا نشد"
                : orphans.size() + " پوشه باقیمانده پیدا شد");
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void confirmDelete() {
        final List<File> selected = new ArrayList<>();
        for (int i = 0; i < orphans.size(); i++) {
            if (list.isItemChecked(i)) selected.add(orphans.get(i));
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

    private void deleteAll(List<File> files) {
        int ok = 0;
        for (File f : files) {
            if (deleteRecursive(f)) ok++;
        }
        Toast.makeText(this, ok + " مورد حذف شد", Toast.LENGTH_LONG).show();
        scan();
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
}
