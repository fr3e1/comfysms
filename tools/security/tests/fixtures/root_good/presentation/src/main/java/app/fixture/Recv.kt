package app.fixture
fun r(c: Context) {
    ContextCompat.registerReceiver(c, rec, filter,
        ContextCompat.RECEIVER_NOT_EXPORTED)
    c.unregisterReceiver(rec)
}
