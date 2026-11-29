package app.fixture
fun a(context: Context) {
    PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    PendingIntent.getActivity(
        context,
        1,
        intent,
        PendingIntent.FLAG_IMMUTABLE
    )
    PendingIntent.getBroadcast(context, 2, intent, PendingIntent.FLAG_MUTABLE)
    val pi = taskStackBuilder.getPendingIntent(3, PendingIntent.FLAG_IMMUTABLE)
    val own = getPendingIntent()
}
