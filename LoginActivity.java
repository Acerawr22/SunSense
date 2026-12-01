
package com.example.sunsense;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.sunsense.network.ApiClient;

import org.json.JSONObject;

public class LoginActivity extends AppCompatActivity {

    private EditText edtEmail, edtPassword;
    private Button btnLogin;
    private TextView txtGoRegister;

    private ApiClient apiClient;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        edtEmail = findViewById(R.id.edtEmail);
        edtPassword = findViewById(R.id.edtPassword);
        btnLogin = findViewById(R.id.btnLogin);
        txtGoRegister = findViewById(R.id.txtGoRegister);

        apiClient = new ApiClient();

        btnLogin.setOnClickListener(v -> login());

        txtGoRegister.setOnClickListener(v -> {
            startActivity(new Intent(
                    LoginActivity.this,
                    RegisterActivity.class
            ));
        });
    }

    private void login() {

        String email = edtEmail.getText().toString().trim();
        String password = edtPassword.getText().toString();

        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(
                    this,
                    "Please enter your email and password.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        btnLogin.setEnabled(false);
        btnLogin.setText("LOGGING IN...");

        try {
            JSONObject data = new JSONObject();
            data.put("email", email);
            data.put("password", password);

            apiClient.login(data, new ApiClient.ApiCallback() {

                @Override
                public void onSuccess(String response) {

                    runOnUiThread(() -> {
                        try {
                            JSONObject result = new JSONObject(response);

                            if (result.optBoolean("success")) {

                                String token = result.optString("token", "");

                                if (token.isEmpty()) {
                                    showError(
                                            "Server did not return an authentication token."
                                    );
                                    return;
                                }

                                // Get the user information returned by PHP
                                JSONObject user = result.optJSONObject("user");

                                if (user == null) {
                                    showError(
                                            "User information was not returned by the server."
                                    );
                                    return;
                                }

                                String fullName = user.optString(
                                        "full_name",
                                        ""
                                ).trim();

                                String userEmail = user.optString(
                                        "email",
                                        email
                                ).trim();

                                if (fullName.isEmpty()) {
                                    showError(
                                            "Your full name was not returned by the server. Check login.php."
                                    );
                                    return;
                                }

                                // Save the session information
                                SharedPreferences preferences =
                                        getSharedPreferences(
                                                "SunSenseSession",
                                                MODE_PRIVATE
                                        );

                                preferences.edit()
                                        .putString("auth_token", token)
                                        .putString("full_name", fullName)
                                        .putString("email", userEmail)
                                        .apply();

                                Toast.makeText(
                                        LoginActivity.this,
                                        "Welcome, " + fullName + "!",
                                        Toast.LENGTH_SHORT
                                ).show();

                                Intent intent = new Intent(
                                        LoginActivity.this,
                                        MainActivity.class
                                );

                                startActivity(intent);
                                finish();

                            } else {
                                showError(result.optString(
                                        "message",
                                        "Invalid email or password."
                                ));
                            }

                        } catch (Exception e) {
                            showError("Invalid server response: " + e.getMessage());
                        }
                    });
                }

                @Override
                public void onError(String error) {

                    runOnUiThread(() ->
                            showError("Connection error: " + error)
                    );
                }
            });

        } catch (Exception e) {
            showError("Unable to prepare login request.");
        }
    }

    private void showError(String message) {

        btnLogin.setEnabled(true);
        btnLogin.setText("LOGIN");

        Toast.makeText(
                LoginActivity.this,
                message,
                Toast.LENGTH_LONG
        ).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (apiClient != null) {
            apiClient.shutdown();
        }
    }
}
