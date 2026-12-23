package com.quicksigma.medicalclock.alarm

object AlarmContract {
    const val ACTION_ALARM = "com.quicksigma.medicalclock.action.ALARM"
    const val ACTION_TAKEN = "com.quicksigma.medicalclock.action.TAKEN"
    const val ACTION_SNOOZE = "com.quicksigma.medicalclock.action.SNOOZE"
    const val ACTION_DOSE_DONE = "com.quicksigma.medicalclock.action.DOSE_DONE"

    const val EXTRA_ALARM_ID = "alarm_id"
    const val EXTRA_TREATMENT_ID = "treatment_id"
    const val EXTRA_MED_NAME = "med_name"
    const val EXTRA_DOSE_LABEL = "dose_label"
    const val EXTRA_SCHEDULED_AT = "scheduled_at"
    const val EXTRA_LOGICAL_AT = "logical_at"
    const val EXTRA_IS_SNOOZE = "is_snooze"
    const val EXTRA_ORIGIN_AT = "origin_at"

    const val SNOOZE_REQ_OFFSET = 100_000
    const val RING_REQ_OFFSET = 300_000
    const val TAKE_REQ_OFFSET = 400_000
    const val SNOOZE_ACT_REQ_OFFSET = 500_000
    const val NOTIF_BASE = 2000
}
