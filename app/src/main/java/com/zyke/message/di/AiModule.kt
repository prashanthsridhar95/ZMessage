package com.zyke.message.di

import android.content.Context
import com.zyke.message.domain.repository.CustomCategoryRepository
import kotlinx.coroutines.CoroutineScope

/** The on-device AI. */
interface AiParts {
    /**
     * The on-device AI (Gemini Nano through the phone's AI Core service): off until switched on in Settings, never in the demo
     * (no engine is built then), never from the SMS receiver. Built on first use by a screen.
     */
    val ai: com.zyke.message.data.ai.AiHub
}

internal class AiModule(private val context: Context, private val demo: Boolean, private val appScope: CoroutineScope, private val customCategories: () -> CustomCategoryRepository) : AiParts {
    override val ai by lazy { com.zyke.message.data.ai.AiHub(context, demo, appScope) { customCategories().state.value.categories } }
}
