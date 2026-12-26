package com.example.a11ydemo;

import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class FakeBankActivity extends AppCompatActivity {
    public static TextView statusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_fake_bank);
        statusView = findViewById(R.id.txtStatus);
        statusView.setText("Statut : envoi de la demande au PC...");
    }

    public static void updateStatus(String msg) {
        if (statusView != null) {
            statusView.post(() -> statusView.setText(msg));
        }
    }
}