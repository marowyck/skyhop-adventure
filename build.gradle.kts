buildscript {
    dependencies {
        // O AGP 9 já traz suporte a Kotlin; aqui só fixamos a versão do compilador.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.ksp) apply false
}
