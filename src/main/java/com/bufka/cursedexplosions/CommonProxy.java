package com.bufka.cursedexplosions;

/**
 * Общий прокси (сервер + клиент до вызова клиентских хуков).
 * Рендер здесь не регистрируется.
 */
public class CommonProxy {

    public void registerRenderers() {
        // no-op на сервере
    }
}
