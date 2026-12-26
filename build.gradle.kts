plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}

// Номер версии растёт сам с каждой сборкой на GitHub. Файл app/build.gradle.kts с паролем руками менять не нужно:
// здесь в нём подменяются только номера версии (на сервере сборки, в репозиторий это не записывается).
val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
if (run != null) {
    val f = file("app/build.gradle.kts")
    var text = f.readText()
    text = text.replace(Regex("versionCode\\s*=\\s*\\d+"), "versionCode = ${1000 + run}")
    text = text.replace(Regex("versionName\\s*=\\s*\"[^\"]*\""), "versionName = \"2.$run\"")
    f.writeText(text)
}
