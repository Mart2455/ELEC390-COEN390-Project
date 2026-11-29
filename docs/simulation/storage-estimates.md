# SIM-5 Refrigerated storage estimates

Select a supported category when adding or editing an item, then assign the item to a tracker to see its storage estimate on the tracker card.

| Category | Refrigerated storage estimate at 4 °C or below |
| --- | --- |
| Raw ground meat | 1–2 days |
| Whole raw chicken or turkey | 2–3 days |
| Hard-cooked eggs | 7 days |

The durations come from Health Canada's [Safe food storage](https://www.canada.ca/en/health-canada/services/general-food-safety-tips/safe-food-storage.html) chart. The lookup uses specific food categories because existing groups such as Meat & Seafood include foods with different storage guidance. Unknown, missing, and broad categories display **Estimate unavailable**.

The estimate describes the total recommended refrigerated storage duration under the stated conditions. It does not calculate days remaining or change recorded expiry dates and reminders. Follow any earlier package use-by instructions. The app does not establish whether the food has been continuously refrigerated or is safe to eat.

Run the lookup tests from the Android project directory:

```sh
bash gradlew :app:testDebugUnitTest --tests '*StorageEstimateTest'
```
