package app.fixture
fun f(id: Long, count: Int) {
    Timber.v("thread $id has ${count} parts")
    Timber.d("name $fileName") // log-ok: random cache file
    // Timber.v("commented $body")
}
