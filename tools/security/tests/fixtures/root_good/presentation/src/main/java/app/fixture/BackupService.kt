package app.fixture
class BackupService : Service() {
    fun go() { ServiceCompat.startForeground(this, 1, n, 1) }
}
