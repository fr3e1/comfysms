package app.fixture
fun a(context: Context) {
    PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT)
    PendingIntent.getService(context, 1, intent, PendingIntent.FLAG_MUTABLE)
}
