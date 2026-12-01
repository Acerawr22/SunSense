
package com.example.sunsense;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.sunsense.network.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Window;
import android.view.WindowManager;

public class SettingsFragment extends Fragment {

    private static final String PREFS_NAME = "SunSenseSettings";
    private static final String KEY_SKIN_TYPE = "skin_type";
    private static final String KEY_EMERGENCY_CONTACTS = "emergency_contacts";

    private static final String KEY_OLD_CONTACT_NAME = "emergency_contact_name";
    private static final String KEY_OLD_CONTACT_NUMBERS = "emergency_contact_numbers";

    private final double[] skinLimits = {
            200, 250, 300, 450, 600, 1000
    };

    private SharedPreferences preferences;

    private Spinner skinTypeSpinner;

    private TextView uvDoseText;
    private TextView uvLimitText;

    private TextView deviceStatusText;
    private TextView deviceNameText;
    private TextView firmwareText;
    private TextView appVersionText;

    private EditText contactNameInput;
    private EditText contactNumberInput;

    private LinearLayout emergencyContactsContainer;

    private Button logoutButton;
    private Button deleteAccountButton;

    private ApiClient apiClient;

    public SettingsFragment() {
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        preferences = requireContext().getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        );

        apiClient = new ApiClient();
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(
                R.layout.fragment_settings,
                container,
                false
        );
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);

        initializeViews(view);
        migrateOldEmergencyContact();
        setupSkinType();
        setupEmergencyContacts();
        setupButtons(view);
        loadDeviceInformation();
        updateUVDose();
    }

    private void initializeViews(View view) {

        skinTypeSpinner = view.findViewById(R.id.skinTypeSpinner);

        uvDoseText = view.findViewById(R.id.uvDoseText);
        uvLimitText = view.findViewById(R.id.uvLimitText);

        deviceStatusText = view.findViewById(R.id.deviceStatusText);
        deviceNameText = view.findViewById(R.id.deviceNameText);
        firmwareText = view.findViewById(R.id.firmwareText);
        appVersionText = view.findViewById(R.id.appVersionText);

        contactNameInput = view.findViewById(R.id.contactNameInput);
        contactNumberInput = view.findViewById(R.id.contactNumberInput);

        emergencyContactsContainer =
                view.findViewById(R.id.emergencyContactsContainer);

        logoutButton = view.findViewById(R.id.logoutButton);
        deleteAccountButton = view.findViewById(R.id.deleteAccountButton);
    }

    // ---------------------------------------------------------
    // PERSONALIZATION
    // ---------------------------------------------------------

    private void setupSkinType() {

        String[] skinTypes = {
                "Skin Type 1 - Very fair",
                "Skin Type 2 - Fair",
                "Skin Type 3 - Medium",
                "Skin Type 4 - Olive",
                "Skin Type 5 - Brown",
                "Skin Type 6 - Dark brown"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_item,
                skinTypes
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        skinTypeSpinner.setAdapter(adapter);

        int savedSkinType = preferences.getInt(KEY_SKIN_TYPE, 3);
        int selectedPosition = Math.max(
                0,
                Math.min(5, savedSkinType - 1)
        );

        skinTypeSpinner.setSelection(selectedPosition, false);
        updateUVLimit(savedSkinType);

        skinTypeSpinner.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id
                    ) {
                        int skinType = position + 1;

                        int previousSkinType = preferences.getInt(
                                KEY_SKIN_TYPE,
                                3
                        );

                        preferences.edit()
                                .putInt(KEY_SKIN_TYPE, skinType)
                                .apply();

                        updateUVLimit(skinType);

                        if (skinType != previousSkinType) {
                            sendCommand("SKIN=" + skinType);
                        }
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {
                    }
                }
        );
    }

    private void updateUVLimit(int skinType) {

        int index = Math.max(0, Math.min(5, skinType - 1));

        uvLimitText.setText(
                String.format(
                        Locale.getDefault(),
                        "Personalized daily UV limit: %.0f",
                        skinLimits[index]
                )
        );
    }

    private void updateUVDose() {

        MainActivity activity = (MainActivity) requireActivity();
        JSONObject data = activity.getLatestSensorData();

        if (data == null) {
            uvDoseText.setText(
                    "Daily UV exposure: Waiting for device data"
            );
            return;
        }

        double dose = data.optDouble("uv_dose", 0);

        uvDoseText.setText(
                String.format(
                        Locale.getDefault(),
                        "Daily UV exposure: %.2f",
                        dose
                )
        );
    }

    // ---------------------------------------------------------
    // EMERGENCY CONTACTS
    // ---------------------------------------------------------

    private void migrateOldEmergencyContact() {

        String existingContacts = preferences.getString(
                KEY_EMERGENCY_CONTACTS,
                null
        );

        if (existingContacts != null) {
            return;
        }

        String oldName = preferences.getString(
                KEY_OLD_CONTACT_NAME,
                ""
        );

        String oldNumbers = preferences.getString(
                KEY_OLD_CONTACT_NUMBERS,
                ""
        );

        JSONArray migratedContacts = new JSONArray();

        if (!oldNumbers.trim().isEmpty()) {

            String[] numbers = oldNumbers.split(",");

            for (String number : numbers) {

                String cleanedNumber = number.trim();

                if (cleanedNumber.isEmpty()) {
                    continue;
                }

                JSONObject contact = new JSONObject();

                try {
                    contact.put(
                            "name",
                            oldName.trim().isEmpty()
                                    ? "Emergency Contact"
                                    : oldName.trim()
                    );

                    contact.put("phone", cleanedNumber);

                    migratedContacts.put(contact);

                } catch (Exception e) {
                    android.util.Log.e(
                            "SunSenseSettings",
                            "Could not migrate old contact.",
                            e
                    );
                }
            }
        }

        preferences.edit()
                .putString(
                        KEY_EMERGENCY_CONTACTS,
                        migratedContacts.toString()
                )
                .apply();
    }

    private void setupEmergencyContacts() {

        Button addContactButton =
                requireView().findViewById(R.id.addContactButton);

        addContactButton.setOnClickListener(v -> addEmergencyContact());

        renderEmergencyContacts();
    }

    private void addEmergencyContact() {

        String name = contactNameInput.getText()
                .toString()
                .trim();

        String phone = contactNumberInput.getText()
                .toString()
                .trim();

        if (name.isEmpty()) {
            contactNameInput.setError("Enter the contact name.");
            return;
        }

        if (phone.isEmpty()) {
            contactNumberInput.setError("Enter a mobile number.");
            return;
        }

        String digitsOnly = phone.replaceAll("[^0-9]", "");

        if (digitsOnly.length() < 10 || digitsOnly.length() > 13) {
            contactNumberInput.setError("Enter a valid mobile number.");
            return;
        }

        JSONArray contacts = getEmergencyContacts();

        try {

            JSONObject contact = new JSONObject();
            contact.put("name", name);
            contact.put("phone", phone);

            contacts.put(contact);

            preferences.edit()
                    .putString(
                            KEY_EMERGENCY_CONTACTS,
                            contacts.toString()
                    )
                    .apply();

            contactNameInput.setText("");
            contactNumberInput.setText("");

            renderEmergencyContacts();

            Toast.makeText(
                    requireContext(),
                    "Emergency contact added.",
                    Toast.LENGTH_SHORT
            ).show();

        } catch (Exception e) {

            Toast.makeText(
                    requireContext(),
                    "Unable to save this contact.",
                    Toast.LENGTH_SHORT
            ).show();

            android.util.Log.e(
                    "SunSenseSettings",
                    "Error adding emergency contact.",
                    e
            );
        }
    }

    private JSONArray getEmergencyContacts() {

        String savedContacts = preferences.getString(
                KEY_EMERGENCY_CONTACTS,
                "[]"
        );

        try {
            return new JSONArray(savedContacts);

        } catch (Exception e) {
            android.util.Log.e(
                    "SunSenseSettings",
                    "Invalid emergency contacts data.",
                    e
            );

            return new JSONArray();
        }
    }

    private void renderEmergencyContacts() {

        emergencyContactsContainer.removeAllViews();

        JSONArray contacts = getEmergencyContacts();

        if (contacts.length() == 0) {

            TextView emptyText = new TextView(requireContext());

            emptyText.setText("No emergency contacts added yet.");
            emptyText.setTextColor(0xFFA5A5B2);
            emptyText.setTextSize(13);
            emptyText.setPadding(0, 12, 0, 8);

            emergencyContactsContainer.addView(emptyText);
            return;
        }

        for (int i = 0; i < contacts.length(); i++) {

            JSONObject contact = contacts.optJSONObject(i);

            if (contact == null) {
                continue;
            }

            final int contactIndex = i;

            String name = contact.optString(
                    "name",
                    "Emergency Contact"
            );

            String phone = contact.optString("phone", "");

            LinearLayout row = new LinearLayout(requireContext());

            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(12, 12, 8, 12);
            row.setBackgroundColor(0xFF292938);

            LinearLayout details = new LinearLayout(requireContext());

            details.setOrientation(LinearLayout.VERTICAL);

            LinearLayout.LayoutParams detailsParams =
                    new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f
                    );

            TextView nameText = new TextView(requireContext());
            nameText.setText(name);
            nameText.setTextColor(0xFFFFFFFF);
            nameText.setTextSize(14);
            nameText.setTypeface(null, Typeface.BOLD);

            TextView phoneText = new TextView(requireContext());
            phoneText.setText(phone);
            phoneText.setTextColor(0xFFA5A5B2);
            phoneText.setTextSize(13);
            phoneText.setPadding(0, 4, 0, 0);

            details.addView(nameText);
            details.addView(phoneText);

            Button removeButton = new Button(requireContext());
            removeButton.setText("Remove");
            removeButton.setAllCaps(false);
            removeButton.setTextColor(0xFFFFFFFF);
            removeButton.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(0xFF573B48)
            );

            removeButton.setOnClickListener(v ->
                    removeEmergencyContact(contactIndex)
            );

            row.addView(details, detailsParams);

            row.addView(
                    removeButton,
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    )
            );

            LinearLayout.LayoutParams rowParams =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );

            rowParams.setMargins(0, 8, 0, 0);

            emergencyContactsContainer.addView(row, rowParams);
        }
    }

    private void removeEmergencyContact(int index) {

        JSONArray oldContacts = getEmergencyContacts();
        JSONArray updatedContacts = new JSONArray();

        for (int i = 0; i < oldContacts.length(); i++) {

            if (i == index) {
                continue;
            }

            JSONObject contact = oldContacts.optJSONObject(i);

            if (contact != null) {
                updatedContacts.put(contact);
            }
        }

        preferences.edit()
                .putString(
                        KEY_EMERGENCY_CONTACTS,
                        updatedContacts.toString()
                )
                .apply();

        renderEmergencyContacts();

        Toast.makeText(
                requireContext(),
                "Emergency contact removed.",
                Toast.LENGTH_SHORT
        ).show();
    }

    // ---------------------------------------------------------
    // BUTTONS
    // ---------------------------------------------------------

    private void setupButtons(View view) {

        Button resetButton =
                view.findViewById(R.id.resetUVDoseButton);

        resetButton.setOnClickListener(v -> {

            MainActivity activity = (MainActivity) requireActivity();

            if (!activity.isDeviceConnected()) {

                Toast.makeText(
                        requireContext(),
                        "Connect your SunSense device before resetting UV dose.",
                        Toast.LENGTH_LONG
                ).show();

                return;
            }

            activity.sendDeviceCommand("RESET_DAILY");

            uvDoseText.setText("Daily UV exposure: Reset requested");

            Toast.makeText(
                    requireContext(),
                    "Daily UV dose reset command sent.",
                    Toast.LENGTH_SHORT
            ).show();
        });

        if (logoutButton != null) {
            logoutButton.setOnClickListener(v ->
                    showLogoutConfirmation()
            );
        }

        if (deleteAccountButton != null) {
            deleteAccountButton.setOnClickListener(v ->
                    showDeleteAccountWarning()
            );
        }
    }

    // ---------------------------------------------------------
    // LOG OUT
    // ---------------------------------------------------------

    private void showLogoutConfirmation() {

        if (!isAdded()) return;

        Dialog dialog = new Dialog(requireContext());

        LinearLayout root = createDialogContainer();

        TextView icon = new TextView(requireContext());
        icon.setText("↗");
        icon.setTextColor(Color.WHITE);
        icon.setTextSize(28);
        icon.setTypeface(null, Typeface.BOLD);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(createRoundedBackground(0xFF39304F, 100));

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(dp(62), dp(62));
        iconParams.gravity = Gravity.CENTER;
        iconParams.bottomMargin = dp(20);

        root.addView(icon, iconParams);

        TextView title = createDialogText(
                "Log out of SunSense?",
                21,
                Color.WHITE,
                true
        );
        title.setGravity(Gravity.CENTER);

        root.addView(title);

        TextView description = createDialogText(
                "You will be signed out of this device and returned "
                        + "to the login screen. Your saved settings "
                        + "and account records will remain intact.",
                14,
                0xFFA5A5B2,
                false
        );
        description.setGravity(Gravity.CENTER);
        description.setLineSpacing(dp(4), 1f);

        LinearLayout.LayoutParams descriptionParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        descriptionParams.setMargins(0, dp(12), 0, dp(22));
        root.addView(description, descriptionParams);

        LinearLayout buttons = new LinearLayout(requireContext());
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button cancelButton = createDialogButton(
                "Cancel",
                0xFF363646,
                Color.WHITE
        );

        Button confirmButton = createDialogButton(
                "Log Out",
                0xFF66518F,
                Color.WHITE
        );

        LinearLayout.LayoutParams cancelParams =
                new LinearLayout.LayoutParams(0, dp(48), 1f);
        cancelParams.setMargins(0, 0, dp(8), 0);

        buttons.addView(cancelButton, cancelParams);

        LinearLayout.LayoutParams confirmParams =
                new LinearLayout.LayoutParams(0, dp(48), 1f);
        confirmParams.setMargins(dp(8), 0, 0, 0);

        buttons.addView(confirmButton, confirmParams);

        root.addView(buttons);

        dialog.setContentView(root);
        configureCustomDialog(dialog);

        cancelButton.setOnClickListener(v -> dialog.dismiss());

        confirmButton.setOnClickListener(v -> {
            dialog.dismiss();
            performLogout();
        });

        dialog.show();
        configureCustomDialog(dialog);
    }

    private void performLogout() {

        if (!isAdded()) return;

        Context context = requireContext();

        // Clear only the authentication session.
        context.getSharedPreferences(
                "SunSenseSession",
                Context.MODE_PRIVATE
        ).edit().clear().commit();

        // Clear the saved sunscreen timer so it is not restored
        // after another account signs in on this device.
        context.getSharedPreferences(
                "SunSenseSunscreenTimer",
                Context.MODE_PRIVATE
        ).edit().clear().commit();

        Toast.makeText(
                context,
                "You have been logged out.",
                Toast.LENGTH_SHORT
        ).show();

        Intent intent = new Intent(
                requireActivity(),
                LoginActivity.class
        );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK |
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);
    }

    // ---------------------------------------------------------
    // DELETE ACCOUNT
    // ---------------------------------------------------------

    private void showDeleteAccountWarning() {

        if (!isAdded()) return;

        Dialog dialog = new Dialog(requireContext());

        LinearLayout root = createDialogContainer();

        TextView icon = new TextView(requireContext());
        icon.setText("!");
        icon.setTextColor(Color.WHITE);
        icon.setTextSize(27);
        icon.setTypeface(null, Typeface.BOLD);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(createRoundedBackground(0xFF573B48, 100));

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(dp(62), dp(62));
        iconParams.gravity = Gravity.CENTER;
        iconParams.bottomMargin = dp(20);

        root.addView(icon, iconParams);

        TextView title = createDialogText(
                "Delete your account?",
                21,
                Color.WHITE,
                true
        );
        title.setGravity(Gravity.CENTER);

        root.addView(title);

        TextView description = createDialogText(
                "This action is permanent. Your SunSense account and "
                        + "all associated information will be erased.",
                14,
                0xFFA5A5B2,
                false
        );
        description.setGravity(Gravity.CENTER);
        description.setLineSpacing(dp(4), 1f);

        LinearLayout.LayoutParams descriptionParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        descriptionParams.setMargins(0, dp(12), 0, dp(18));
        root.addView(description, descriptionParams);

        LinearLayout details = new LinearLayout(requireContext());
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(15), dp(13), dp(15), dp(13));
        details.setBackground(
                createRoundedBackground(0xFF292938, 14)
        );

        String[] items = {
                "Account information",
                "Sensor and UV exposure records",
                "Activity and emergency records",
                "Sunscreen records and feedback"
        };

        for (String item : items) {

            TextView row = createDialogText(
                    "•  " + item,
                    13,
                    0xFFD0D0DA,
                    false
            );

            LinearLayout.LayoutParams rowParams =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );

            rowParams.bottomMargin = dp(8);
            details.addView(row, rowParams);
        }

        root.addView(details);

        TextView warning = createDialogText(
                "This cannot be undone.",
                12,
                0xFFFF8585,
                true
        );
        warning.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams warningParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        warningParams.setMargins(0, dp(15), 0, dp(20));
        root.addView(warning, warningParams);

        LinearLayout buttons = new LinearLayout(requireContext());
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button cancelButton = createDialogButton(
                "Cancel",
                0xFF363646,
                Color.WHITE
        );

        Button continueButton = createDialogButton(
                "Continue",
                0xFF9B414D,
                Color.WHITE
        );

        LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(0, dp(48), 1f);

        buttonParams.setMargins(0, 0, dp(8), 0);
        buttons.addView(cancelButton, buttonParams);

        LinearLayout.LayoutParams continueParams =
                new LinearLayout.LayoutParams(0, dp(48), 1f);

        continueParams.setMargins(dp(8), 0, 0, 0);
        buttons.addView(continueButton, continueParams);

        root.addView(buttons);

        dialog.setContentView(root);
        configureCustomDialog(dialog);

        cancelButton.setOnClickListener(v -> dialog.dismiss());

        continueButton.setOnClickListener(v -> {
            dialog.dismiss();
            showDeletePasswordDialog();
        });

        dialog.show();
        configureCustomDialog(dialog);
    }

    private void showDeletePasswordDialog() {

        if (!isAdded()) return;

        Dialog dialog = new Dialog(requireContext());

        LinearLayout root = createDialogContainer();

        TextView icon = new TextView(requireContext());
        icon.setText("●");
        icon.setTextColor(0xFFFF8585);
        icon.setTextSize(25);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(createRoundedBackground(0xFF573B48, 100));

        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(dp(58), dp(58));
        iconParams.gravity = Gravity.CENTER;
        iconParams.bottomMargin = dp(18);

        root.addView(icon, iconParams);

        TextView title = createDialogText(
                "Confirm your password",
                20,
                Color.WHITE,
                true
        );
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView description = createDialogText(
                "For your security, enter your current password "
                        + "to confirm account deletion.",
                14,
                0xFFA5A5B2,
                false
        );
        description.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams descriptionParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );

        descriptionParams.setMargins(0, dp(10), 0, dp(22));
        root.addView(description, descriptionParams);

        LinearLayout passwordContainer = new LinearLayout(requireContext());
        passwordContainer.setOrientation(LinearLayout.HORIZONTAL);
        passwordContainer.setGravity(Gravity.CENTER_VERTICAL);
        passwordContainer.setPadding(dp(14), 0, dp(12), 0);
        passwordContainer.setBackground(
                createRoundedBackground(0xFF292938, 12)
        );

        EditText passwordInput = new EditText(requireContext());
        passwordInput.setSingleLine(true);
        passwordInput.setHint("Enter your password");
        passwordInput.setHintTextColor(0xFF888897);
        passwordInput.setTextColor(Color.WHITE);
        passwordInput.setTextSize(14);
        passwordInput.setPadding(0, dp(13), 0, dp(13));
        passwordInput.setBackgroundColor(Color.TRANSPARENT);
        passwordInput.setInputType(
                InputType.TYPE_CLASS_TEXT |
                        InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        passwordInput.setLayoutParams(
                new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                )
        );

        TextView showPassword = new TextView(requireContext());
        showPassword.setText("SHOW");
        showPassword.setTextColor(0xFFB9A2FF);
        showPassword.setTextSize(11);
        showPassword.setTypeface(null, Typeface.BOLD);
        showPassword.setPadding(dp(10), dp(12), 0, dp(12));

        showPassword.setOnClickListener(v -> {

            boolean currentlyHidden =
                    (passwordInput.getInputType()
                            & InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0;

            int cursor = passwordInput.getSelectionStart();

            if (currentlyHidden) {
                passwordInput.setInputType(
                        InputType.TYPE_CLASS_TEXT |
                                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                );
                showPassword.setText("HIDE");
            } else {
                passwordInput.setInputType(
                        InputType.TYPE_CLASS_TEXT |
                                InputType.TYPE_TEXT_VARIATION_PASSWORD
                );
                showPassword.setText("SHOW");
            }

            passwordInput.setSelection(
                    Math.max(0, cursor)
            );
        });

        passwordContainer.addView(passwordInput);
        passwordContainer.addView(showPassword);

        LinearLayout.LayoutParams passwordParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(52)
                );

        passwordParams.bottomMargin = dp(22);
        root.addView(passwordContainer, passwordParams);

        LinearLayout buttons = new LinearLayout(requireContext());
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button cancelButton = createDialogButton(
                "Cancel",
                0xFF363646,
                Color.WHITE
        );

        Button deleteButton = createDialogButton(
                "Delete Account",
                0xFF9B414D,
                Color.WHITE
        );

        LinearLayout.LayoutParams cancelParams =
                new LinearLayout.LayoutParams(0, dp(48), 1f);
        cancelParams.setMargins(0, 0, dp(8), 0);

        buttons.addView(cancelButton, cancelParams);

        LinearLayout.LayoutParams deleteParams =
                new LinearLayout.LayoutParams(0, dp(48), 1f);
        deleteParams.setMargins(dp(8), 0, 0, 0);

        buttons.addView(deleteButton, deleteParams);

        root.addView(buttons);

        dialog.setContentView(root);
        configureCustomDialog(dialog);

        cancelButton.setOnClickListener(v -> dialog.dismiss());

        deleteButton.setOnClickListener(v -> {

            String password = passwordInput.getText().toString();

            if (password.trim().isEmpty()) {
                passwordInput.setError("Password is required.");
                passwordInput.requestFocus();
                return;
            }

            dialog.dismiss();
            deleteAccount(password);
        });

        dialog.show();
        configureCustomDialog(dialog);
    }

    // ---------------------------------------------------------
    // CUSTOM DIALOG HELPERS
    // ---------------------------------------------------------

    private LinearLayout createDialogContainer() {

        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(26), dp(24), dp(24));

        root.setBackground(
                createRoundedBackground(0xFF20202E, 24)
        );

        return root;
    }

    private TextView createDialogText(
            String text,
            float size,
            int color,
            boolean bold
    ) {

        TextView view = new TextView(requireContext());

        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);

        if (bold) {
            view.setTypeface(null, Typeface.BOLD);
        }

        return view;
    }

    private Button createDialogButton(
            String text,
            int backgroundColor,
            int textColor
    ) {

        Button button = new Button(requireContext());

        button.setText(text);
        button.setTextSize(13);
        button.setTextColor(textColor);
        button.setAllCaps(false);
        button.setTypeface(null, Typeface.BOLD);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setStateListAnimator(null);

        button.setBackground(
                createRoundedBackground(backgroundColor, 12)
        );

        return button;
    }

    private GradientDrawable createRoundedBackground(
            int color,
            int radius
    ) {

        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));

        return drawable;
    }

    private int dp(float value) {

        return (int) (
                value * getResources()
                        .getDisplayMetrics()
                        .density + 0.5f
        );
    }

    private void configureCustomDialog(Dialog dialog) {

        Window window = dialog.getWindow();

        if (window == null) return;

        window.setBackgroundDrawableResource(
                android.R.color.transparent
        );

        window.addFlags(
                WindowManager.LayoutParams.FLAG_DIM_BEHIND
        );

        WindowManager.LayoutParams params =
                window.getAttributes();

        params.width = (int) (
                getResources().getDisplayMetrics().widthPixels * 0.90
        );

        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        params.dimAmount = 0.65f;

        window.setAttributes(params);
    }

    // ---------------------------------------------------------
    // DELETE ACCOUNT API
    // ---------------------------------------------------------

    private void deleteAccount(String password) {

        if (!isAdded()) {
            return;
        }

        SharedPreferences sessionPreferences =
                requireContext().getSharedPreferences(
                        "SunSenseSession",
                        Context.MODE_PRIVATE
                );

        String token = sessionPreferences.getString(
                "auth_token",
                ""
        );

        if (token.isEmpty()) {

            Toast.makeText(
                    requireContext(),
                    "Your session has expired. Please log in again.",
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        if (deleteAccountButton != null) {
            deleteAccountButton.setEnabled(false);
            deleteAccountButton.setText("DELETING ACCOUNT...");
        }

        apiClient.deleteAccount(
                password,
                token,
                new ApiClient.ApiCallback() {

                    @Override
                    public void onSuccess(String response) {

                        if (!isAdded()) {
                            return;
                        }

                        try {

                            JSONObject result = new JSONObject(response);

                            if (result.optBoolean("success", false)) {

                                Toast.makeText(
                                        requireContext(),
                                        "Your SunSense account has been deleted.",
                                        Toast.LENGTH_LONG
                                ).show();

                                clearLocalAccountData();

                                Intent intent = new Intent(
                                        requireActivity(),
                                        LoginActivity.class
                                );

                                intent.setFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK |
                                                Intent.FLAG_ACTIVITY_CLEAR_TASK
                                );

                                startActivity(intent);

                            } else {
                                restoreDeleteButton();

                                Toast.makeText(
                                        requireContext(),
                                        result.optString(
                                                "message",
                                                "Account deletion failed."
                                        ),
                                        Toast.LENGTH_LONG
                                ).show();
                            }

                        } catch (Exception e) {

                            restoreDeleteButton();

                            Toast.makeText(
                                    requireContext(),
                                    "Invalid server response.",
                                    Toast.LENGTH_LONG
                            ).show();

                            android.util.Log.e(
                                    "SunSenseSettings",
                                    "Account deletion response error.",
                                    e
                            );
                        }
                    }

                    @Override
                    public void onError(String error) {

                        if (!isAdded()) {
                            return;
                        }

                        restoreDeleteButton();

                        String message = error;

                        try {
                            JSONObject result = new JSONObject(error);
                            message = result.optString(
                                    "message",
                                    "Account deletion failed."
                            );
                        } catch (Exception ignored) {
                        }

                        Toast.makeText(
                                requireContext(),
                                message,
                                Toast.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void clearLocalAccountData() {

        Context context = requireContext();

        context.getSharedPreferences(
                "SunSenseSession",
                Context.MODE_PRIVATE
        ).edit().clear().commit();

        context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        ).edit().clear().commit();

        context.getSharedPreferences(
                "SunSenseSunscreenTimer",
                Context.MODE_PRIVATE
        ).edit().clear().commit();
    }

    private void restoreDeleteButton() {

        if (deleteAccountButton != null) {
            deleteAccountButton.setEnabled(true);
            deleteAccountButton.setText("Delete My Account");
        }
    }

    // ---------------------------------------------------------
    // DEVICE COMMANDS
    // ---------------------------------------------------------

    private void sendCommand(String command) {

        if (!isAdded()) {
            return;
        }

        MainActivity activity = (MainActivity) requireActivity();

        if (activity.isDeviceConnected()) {

            activity.sendDeviceCommand(command);

        } else {

            Toast.makeText(
                    requireContext(),
                    "Setting saved. It will sync when SunSense reconnects.",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    // ---------------------------------------------------------
    // DEVICE INFORMATION
    // ---------------------------------------------------------

    private void loadDeviceInformation() {

        MainActivity activity = (MainActivity) requireActivity();

        deviceNameText.setText("Device name: SunSense ESP32-C3");

        deviceStatusText.setText(
                activity.isDeviceConnected()
                        ? "Connection status: Connected"
                        : "Connection status: Disconnected"
        );

        firmwareText.setText(
                "Firmware version: Check device firmware"
        );

        try {

            String version = requireContext()
                    .getPackageManager()
                    .getPackageInfo(
                            requireContext().getPackageName(),
                            0
                    )
                    .versionName;

            appVersionText.setText(
                    "App version: " +
                            (version != null ? version : "Unknown")
            );

        } catch (Exception e) {

            appVersionText.setText("App version: Unknown");
        }
    }

    // ---------------------------------------------------------
    // REFRESH
    // ---------------------------------------------------------

    @Override
    public void onResume() {
        super.onResume();

        if (uvDoseText != null) {
            updateUVDose();
        }

        if (deviceStatusText != null) {
            loadDeviceInformation();
        }

        if (emergencyContactsContainer != null) {
            renderEmergencyContacts();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (apiClient != null) {
            apiClient.shutdown();
        }
    }
}
