package com.quicksigma.medicalclock.alarm

object AlarmContract {
    const val ACTION_ALARM = "com.quicksigma.medicalclock.action.ALARM"
    const val ACTION_TAKEN = "com.quicksigma.medicalclock.action.TAKEN"
    const val ACTION_TAKEN_ALL = "com.quicksigma.medicalclock.action.TAKEN_ALL"
    const val ACTION_SNOOZE = "com.quicksigma.medicalclock.action.SNOOZE"
    const val ACTION_SKIPPED = "com.quicksigma.medicalclock.action.SKIPPED"
    const val ACTION_DOSE_DONE = "com.quicksigma.medicalclock.action.DOSE_DONE"
    const val ACTION_TEST_ALARM = "com.quicksigma.medicalclock.action.TEST_ALARM"
    const val ACTION_TEST_STOP = "com.quicksigma.medicalclock.action.TEST_STOP"

    const val EXTRA_ALARM_ID = "alarm_id"
    const val EXTRA_TREATMENT_ID = "treatment_id"
    const val EXTRA_MED_NAME = "med_name"
    const val EXTRA_DOSE_LABEL = "dose_label"
    const val EXTRA_SCHEDULED_AT = "scheduled_at"
    const val EXTRA_LOGICAL_AT = "logical_at"
    const val EXTRA_IS_SNOOZE = "is_snooze"
    const val EXTRA_IS_REPEAT = "is_repeat"
    const val EXTRA_REPEAT_ATTEMPT = "repeat_attempt"
    const val EXTRA_ORIGIN_AT = "origin_at"

    const val SNOOZE_REQ_OFFSET = 100_000
    const val REPEAT1_REQ_OFFSET = 150_000
    const val REPEAT2_REQ_OFFSET = 160_000
    const val RING_REQ_OFFSET = 300_000
    const val TAKE_REQ_OFFSET = 400_000
    const val SNOOZE_ACT_REQ_OFFSET = 500_000
    const val TAKE_ALL_REQ_OFFSET = 600_000
    const val SKIP_REQ_OFFSET = 700_000
    const val TEST_ALARM_REQ = 800_001
    const val TEST_STOP_REQ = 800_002
    const val OPEN_REQ = 810_000

    const val NOTIF_BASE = 2000
    const val GROUP_NOTIF_BASE = 100_000
    const val INVENTORY_NOTIF_BASE = 900_000
    const val ONGOING_NOTIF_ID = 1999
    const val TEST_NOTIF_ID = 1998
}