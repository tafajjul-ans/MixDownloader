package com.mixdownloader.app;

import android.media.MediaScannerConnection;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoFormat;
import com.yausername.youtubedl_android.mapper.VideoInfo;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private EditText etUrl;
    private Button btnFetch;
    private LinearLayout cardProgress, cardVideoInfo;
    private TextView tvStatus, tvVideoTitle, tvVideoMeta, tvFormatsLabel;
    private ProgressBar progressBar;
    private ListView lvFormats;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<String> formatLabels = new ArrayList<>();
    private final List<String> formatSelectors = new ArrayList<>();
    private String currentUrl = "";
    private boolean engineReady = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etUrl = findViewById(R.id.etUrl);
        btnFetch = findViewById(R.id.btnFetch);
        cardProgress = findViewById(R.id.cardProgress);
        cardVideoInfo = findViewById(R.id.cardVideoInfo);
        tvStatus = findViewById(R.id.tvStatus);
        tvVideoTitle = findViewById(R.id.tvVideoTitle);
        tvVideoMeta = findViewById(R.id.tvVideoMeta);
        tvFormatsLabel = findViewById(R.id.tvFormatsLabel);
        progressBar = findViewById(R.id.progressBar);
        lvFormats = findViewById(R.id.lvFormats);

        initEngine();

        btnFetch.setOnClickListener(v -> {
            String url = etUrl.getText().toString().trim();
            if (url.isEmpty()) {
                Toast.makeText(this, "Pehle video link paste karein", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!engineReady) {
                Toast.makeText(this, "Engine load ho raha hai, 2 sec rukhein...", Toast.LENGTH_SHORT).show();
                return;
            }
            fetchInfo(url);
        });

        lvFormats.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < formatSelectors.size()) {
                startDownload(currentUrl, formatSelectors.get(pos), formatLabels.get(pos));
            }
        });
    }

    private void initEngine() {
        executor.execute(() -> {
            try {
                YoutubeDL.getInstance().init(getApplicationContext());
                FFmpeg.getInstance().init(getApplicationContext());
                engineReady = true;
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Init error: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void fetchInfo(String url) {
        currentUrl = url;
        cardProgress.setVisibility(View.VISIBLE);
        cardVideoInfo.setVisibility(View.GONE);
        tvFormatsLabel.setVisibility(View.GONE);
        progressBar.setIndeterminate(true);
        tvStatus.setText("Fetching video info & sizes...");
        formatLabels.clear();
        formatSelectors.clear();

        executor.execute(() -> {
            try {
                VideoInfo info = YoutubeDL.getInstance().getInfo(url);
                String title = info.getTitle() != null ? info.getTitle() : "Video";
                long dur = info.getDuration();

                // Always add Audio MP3/M4A option first
                formatLabels.add("AUDIO  ·  M4A / MP3 (Best Quality)");
                formatSelectors.add("bestaudio[ext=m4a]/bestaudio");

                List<VideoFormat> fmts = info.getFormats();
                if (fmts != null) {
                    for (VideoFormat f : fmts) {
                        int h = f.getHeight();
                        if (h == 144 || h == 240 || h == 360 || h == 480 || h == 720 || h == 1080) {
                            String sizeTxt = f.getFileSize() > 0
                                    ? String.format(Locale.getDefault(), "%.1f MB", f.getFileSize() / (1024.0 * 1024.0))
                                    : "Size auto";
                            String label = "VIDEO  ·  " + h + "p MP4  ·  " + sizeTxt;
                            if (!formatLabels.contains(label)) {
                                formatLabels.add(label);
                                formatSelectors.add("bestvideo[height<=" + h + "][ext=mp4]+bestaudio[ext=m4a]/best[height<=" + h + "][ext=mp4]/best");
                            }
                        }
                    }
                }

                runOnUiThread(() -> {
                    progressBar.setIndeterminate(false);
                    cardProgress.setVisibility(View.GONE);
                    cardVideoInfo.setVisibility(View.VISIBLE);
                    tvFormatsLabel.setVisibility(View.VISIBLE);
                    tvVideoTitle.setText(title);
                    tvVideoMeta.setText(String.format(Locale.getDefault(), "Duration: %02d:%02d  ·  %d options", dur / 60, dur % 60, formatLabels.size()));
                    lvFormats.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, formatLabels));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    progressBar.setIndeterminate(false);
                    cardProgress.setVisibility(View.GONE);
                    Toast.makeText(this, "Fetch error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void startDownload(String url, String selector, String label) {
        cardProgress.setVisibility(View.VISIBLE);
        progressBar.setIndeterminate(false);
        progressBar.setProgress(0);
        tvStatus.setText("Starting: " + label);

        File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MixDownloader");
        if (!outDir.exists()) outDir.mkdirs();

        executor.execute(() -> {
            try {
                YoutubeDLRequest req = new YoutubeDLRequest(url);
                req.addOption("-f", selector);
                req.addOption("-o", outDir.getAbsolutePath() + "/%(title)s.%(ext)s");
                if (selector.contains("bestvideo")) {
                    req.addOption("--merge-output-format", "mp4");
                }

                YoutubeDL.getInstance().execute(req, null, (progress, etaInSeconds, line) -> {
                        int p = Math.max(0, Math.min(100, progress != null ? progress.intValue() : 0));
                        runOnUiThread(() -> {
                            progressBar.setProgress(p);
                            tvStatus.setText("Downloading: " + p + "%  (ETA " + etaInSeconds + "s)");
                        });
                        return kotlin.Unit.INSTANCE;
                });

                MediaScannerConnection.scanFile(this, new String[]{outDir.getAbsolutePath()}, null, null);
                runOnUiThread(() -> {
                    progressBar.setProgress(100);
                    tvStatus.setText("Saved in Download/MixDownloader!");
                    Toast.makeText(this, "Download Complete!", Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    tvStatus.setText("Download failed");
                    Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }
}
