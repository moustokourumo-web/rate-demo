package com.example.a11ydemo;

import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class FakeBankActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_fake_bank);

        Button btnPayer = findViewById(R.id.btnPayer);
        btnPayer.setOnClickListener(v ->
                Toast.makeText(this, "Paiement FICTIF - demo", Toast.LENGTH_SHORT).show()
        );
    }
}