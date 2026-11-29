package com.example.coen390.fridgefriends.alert;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.coen390.fridgefriends.model.GroceryItem;
import java.util.Set;

//keeps track of the reminders already sent so the same one isn't sent twice
public class ReminderHistory {

    private SharedPreferences history;

    public ReminderHistory(Context context) {
        history = context.getSharedPreferences("ReminderPrefs", Context.MODE_PRIVATE);
    }

    //name + expiry date + type
    public static String getKey(GroceryItem item, ReminderConfig.ReminderType type) {
        return item.getName() + "_" + item.getExpiryDate() + "_" + type.name();
    }

    //true if the reminder was already sent
    public boolean alreadySent(GroceryItem item, ReminderConfig.ReminderType type) {
        return history.getBoolean(getKey(item, type), false);
    }

    //remember that this reminder was sent
    public void saveAsSent(GroceryItem item, ReminderConfig.ReminderType type) {
        history.edit().putBoolean(getKey(item, type), true).apply();
    }

    //forget the reminders of items that are gone (deleted, eaten or date changed)
    public void removeOldReminders(Set<String> keysToKeep) {
        SharedPreferences.Editor editor = history.edit();
        for (String key : history.getAll().keySet()) {
            if (!keysToKeep.contains(key))
                editor.remove(key);
        }
        editor.apply();
    }
}