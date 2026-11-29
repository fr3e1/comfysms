package app.fixture
fun setup(tree: Any) { LoggingSetup.trees(true, tree).forEach { Timber.plant(it) } }
