package app.fixture
fun f(body: String, address: String) {
    Timber.v("sending $body")
    Log.d(TAG, "to ${address}")
}
