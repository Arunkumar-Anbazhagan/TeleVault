package com.televault.core.common.dispatcher

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class Dispatcher(val teleVaultDispatcher: TeleVaultDispatchers)

enum class TeleVaultDispatchers {
    Default,
    IO,
    Main
}
