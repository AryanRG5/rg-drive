package com.drdisagree.teledrive.core.update

import com.drdisagree.teledrive.BuildConfig
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val updateModule = module {
    single {
        UpdateChecker(
            BuildConfig.VERSION_NAME,
            installerAsset = ANDROID_INSTALLER,
            repositories = emptyList()
        )
    }
    workerOf(::UpdateCheckWorker)
    single<UpdateInstaller> { AndroidUpdateInstaller(androidContext()) }
}

/** Nome do APK público (assinado com a chave do Teldra) nas releases do teldra-android. */
const val ANDROID_INSTALLER = "RG_Drive_Topics.apk"
