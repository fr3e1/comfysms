package app.fixture
class A : Activity() {
    override fun onBackPressed() {}
    fun k(c: Int) = c == KeyEvent.KEYCODE_BACK
}
