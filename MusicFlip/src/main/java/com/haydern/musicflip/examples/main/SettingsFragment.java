package com.haydern.musicflip.examples.main;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.Html;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class SettingsFragment extends PreferenceFragmentCompat implements SharedPreferences.OnSharedPreferenceChangeListener {

    private MainActivity activity;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof MainActivity) {
            activity = (MainActivity) context;
        }
    }

    @Override
    public void onDetach() {
        activity = null;
        super.onDetach();
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.root_preferences, rootKey);

        Preference contactPref = findPreference("contact_us_preference");
        if (contactPref != null) {
            contactPref.setOnPreferenceClickListener(preference -> {
                Intent intent = new Intent(Intent.ACTION_SENDTO);
                intent.setData(Uri.parse("mailto:yikhei123@gmail.com"));
                intent.putExtra(Intent.EXTRA_SUBJECT, "Music Flip Issues");
                startActivity(intent);
                return true;
            });
        }

        Preference aboutAppPref = findPreference("about_app_preference");
        if (aboutAppPref != null) {
            aboutAppPref.setOnPreferenceClickListener(preference -> {
                if (getContext() == null) return false;
                new MaterialAlertDialogBuilder(getContext())
                        .setTitle(getString(R.string.about_app_title))
                        .setMessage(getString(R.string.about_app_content))
                        .setPositiveButton(R.string.confirm, null)
                        .show();
                return true;
            });
        }

        Preference getHelpPref = findPreference("get_help_preference");
        if (getHelpPref != null) {
            getHelpPref.setOnPreferenceClickListener(preference -> {
                if (getContext() == null) return false;
                new MaterialAlertDialogBuilder(getContext())
                        .setTitle(getString(R.string.get_help_title))
                        .setMessage(Html.fromHtml(getString(R.string.get_help_content), Html.FROM_HTML_MODE_LEGACY))
                        .setPositiveButton(R.string.confirm, null)
                        .show();
                return true;
            });
        }

        Preference sharePref = findPreference("share_preference");
        if (sharePref != null) {
            sharePref.setOnPreferenceClickListener(preference -> {
                Intent sendIntent = new Intent();
                sendIntent.setAction(Intent.ACTION_SEND);
                sendIntent.putExtra(Intent.EXTRA_TEXT, getString(R.string.share_content));
                sendIntent.setType("text/plain");

                Intent shareIntent = Intent.createChooser(sendIntent, null);
                startActivity(shareIntent);
                return true;
            });
        }

        SwitchPreferenceCompat blinkPref = findPreference("blink_preference");
        SwitchPreferenceCompat nodPref = findPreference("nod_preference");

        if (nodPref != null && blinkPref != null) {
            nodPref.setOnPreferenceChangeListener((preference, newVal) -> {
                boolean value = (Boolean) newVal;
                blinkPref.setChecked(!value);
                return true;
            });

            blinkPref.setOnPreferenceChangeListener((preference, newVal) -> {
                boolean value = (Boolean) newVal;
                nodPref.setChecked(!value);
                return true;
            });
        }

        ListPreference localePref = findPreference("language_preference");
        if (localePref != null) {
            localePref.setOnPreferenceChangeListener((preference, newVal) -> {
                if (getActivity() != null) {
                    Intent refresh = new Intent(getActivity(), MainActivity.class);
                    startActivity(refresh);
                    getActivity().finish();
                }
                return true;
            });
        }

        ListPreference themePref = findPreference("theme_preference");
        if (themePref != null) {
            themePref.setOnPreferenceChangeListener((preference, newValue) -> {
                if (getActivity() != null) {
                    startActivity(new Intent(getActivity(), MainActivity.class));
                    getActivity().finish();
                }
                return true;
            });
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        RecyclerView listView = getListView();
        if (listView != null) {
            listView.setItemAnimator(null);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
        if (prefs != null) {
            prefs.registerOnSharedPreferenceChangeListener(this);
        }
    }

    @Override
    public void onPause() {
        SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
        if (prefs != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(this);
        }
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String s) {
        if (activity != null) {
            activity.loadSettings();
        }
    }
}
