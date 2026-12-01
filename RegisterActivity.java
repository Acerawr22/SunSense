
package com.example.sunsense;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.sunsense.network.ApiClient;

import org.json.JSONObject;

public class RegisterActivity extends AppCompatActivity {

    private EditText edtFullName;
    private EditText edtRegisterEmail;
    private EditText edtRegisterPassword;
    private EditText edtConfirmPassword;

    private Button btnRegister;
    private TextView txtGoLogin;

    private ApiClient apiClient;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        edtFullName = findViewById(R.id.edtFullName);
        edtRegisterEmail = findViewById(R.id.edtRegisterEmail);
        edtRegisterPassword = findViewById(R.id.edtRegisterPassword);
        edtConfirmPassword = findViewById(R.id.edtConfirmPassword);

        btnRegister = findViewById(R.id.btnRegister);
        txtGoLogin = findViewById(R.id.txtGoLogin);

        apiClient = new ApiClient();

        btnRegister.setOnClickListener(v -> registerUser());

        txtGoLogin.setOnClickListener(v -> {
            startActivity(new Intent(
                    RegisterActivity.this,
                    LoginActivity.class
            ));
            finish();
        });
    }

    private void registerUser() {

        String fullName = edtFullName.getText().toString().trim();
        String email = edtRegisterEmail.getText().toString().trim();
        String password = edtRegisterPassword.getText().toString();
        String confirmPassword = edtConfirmPassword.getText().toString();

        if (fullName.isEmpty() || email.isEmpty()
                || password.isEmpty() || confirmPassword.isEmpty()) {

            showMessage("Please complete all fields.");
            return;
        }

        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            showMessage("Please enter a valid email address.");
            return;
        }

        if (password.length() < 8) {
            showMessage("Password must contain at least 8 characters.");
            return;
        }

        if (!password.equals(confirmPassword)) {
            showMessage("Passwords do not match.");
            return;
        }

        btnRegister.setEnabled(false);
        btnRegister.setText("CREATING ACCOUNT...");

        try {

            JSONObject data = new JSONObject();
            data.put("full_name", fullName);
            data.put("email", email);
            data.put("password", password);

            apiClient.register(data, new ApiClient.ApiCallback() {

                @Override
                public void onSuccess(String response) {

                    runOnUiThread(() -> {

                        try {

                            JSONObject result = new JSONObject(response);

                            if (result.optBoolean("success")) {

                                Toast.makeText(
                                        RegisterActivity.this,
                                        "Account created successfully!",
                                        Toast.LENGTH_LONG
                                ).show();

                                Intent intent = new Intent(
                                        RegisterActivity.this,
                                        LoginActivity.class
                                );

                                intent.putExtra("email", email);
                                startActivity(intent);
                                finish();

                            } else {

                                showMessage(result.optString(
                                        "message",
                                        "Registration failed."
                                ));
                            }

                        } catch (Exception e) {
                            showMessage("Invalid server response.");
                        }
                    });
                }

                @Override
                public void onError(String error) {

                    runOnUiThread(() ->
                            showMessage("Connection error: " + error)
                    );
                }
            });

        } catch (Exception e) {
            showMessage("Unable to prepare registration request.");
        }
    }

    private void showMessage(String message) {

        btnRegister.setEnabled(true);
        btnRegister.setText("CREATE ACCOUNT");

        Toast.makeText(
                RegisterActivity.this,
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
