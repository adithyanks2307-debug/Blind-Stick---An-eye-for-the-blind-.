package com.aumento.blindstick;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.aumento.blindstick.Utils.GlobalPreference;

public class IPActivity extends AppCompatActivity {

    private GlobalPreference mGlobalPreference;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_ipactivity);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        mGlobalPreference = new GlobalPreference(getApplicationContext());

        String savedIp = mGlobalPreference.RetriveIP().trim();
        if (!savedIp.isEmpty()) {
            openNextScreen();
        } else {
            getIP();
        }
    }

    public void getIP(){

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("    Enter Your IP Address    ");

        final EditText input = new EditText(IPActivity.this);
        input.setText(mGlobalPreference.RetriveIP());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT);
        input.setLayoutParams(lp);
        input.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        builder.setView(input);
        builder.setPositiveButton("OK", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialogInterface, int i) {
                String enteredIp = input.getText().toString().trim();
                if (enteredIp.isEmpty()) {
                    Toast.makeText(getApplicationContext(), "Please enter a valid IP address", Toast.LENGTH_SHORT).show();
                    getIP();
                    return;
                }

                mGlobalPreference.addIP(enteredIp);
                openNextScreen();

            }
        });
        builder.show();

    }

    private void openNextScreen() {
        Class<?> nextActivity = (mGlobalPreference.isLoggedIn() &&
                !mGlobalPreference.RetriveUID().trim().isEmpty())
                ? MainActivity.class
                : LoginActivity.class;
        startActivity(new Intent(getApplicationContext(), nextActivity));
        finish();
    }

}
