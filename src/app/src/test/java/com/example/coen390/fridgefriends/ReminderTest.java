package com.example.coen390.fridgefriends;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import com.example.coen390.fridgefriends.alert.ReminderConfig;
import com.example.coen390.fridgefriends.alert.ReminderHistory;
import com.example.coen390.fridgefriends.alert.ReminderNotifier;
import com.example.coen390.fridgefriends.model.GroceryItem;

import org.junit.Test;

//checks the reminder text and the reminder history key
public class ReminderTest {

    //first reminder: says how many days are left
    @Test
    public void titleFirstReminder() {
        assertEquals("milk expires in 5 days",
                ReminderNotifier.buildTitle("milk", ReminderConfig.ReminderType.FIRST, 5));
    }

    //second reminder: says tomorrow
    @Test
    public void titleSecondReminder() {
        assertEquals("milk expires tomorrow",
                ReminderNotifier.buildTitle("milk", ReminderConfig.ReminderType.SECOND, 1));
    }

    //dd/MM date is shown with the right day and month
    @Test
    public void textShowsRightDate() {
        assertEquals("Expiry date: Dec 2, 2026", ReminderNotifier.buildText("02/12/2026"));
        assertEquals("Expiry date: Nov 30, 2026", ReminderNotifier.buildText("30/11/2026"));
    }

    //same item, same date: same key, so the reminder is not sent twice
    @Test
    public void sameItemSameKey() {
        GroceryItem item1 = new GroceryItem("milk", true, "02/12/2026");
        GroceryItem item2 = new GroceryItem("milk", true, "02/12/2026");
        assertEquals(ReminderHistory.getKey(item1, ReminderConfig.ReminderType.FIRST),
                ReminderHistory.getKey(item2, ReminderConfig.ReminderType.FIRST));
    }

    //date changed: new key, so the item gets a new reminder
    @Test
    public void newDateNewKey() {
        GroceryItem before = new GroceryItem("milk", true, "02/12/2026");
        GroceryItem after = new GroceryItem("milk", true, "05/12/2026");
        assertNotEquals(ReminderHistory.getKey(before, ReminderConfig.ReminderType.FIRST),
                ReminderHistory.getKey(after, ReminderConfig.ReminderType.FIRST));
    }

    //first and second reminder have different keys, so both can be sent
    @Test
    public void firstAndSecondDifferentKeys() {
        GroceryItem item = new GroceryItem("milk", true, "02/12/2026");
        assertNotEquals(ReminderHistory.getKey(item, ReminderConfig.ReminderType.FIRST),
                ReminderHistory.getKey(item, ReminderConfig.ReminderType.SECOND));
    }
}