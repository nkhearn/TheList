package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.ReceiptRepository
import com.example.ocr.GeminiNanoReceiptExtractor

class AppViewModelFactory(context: Context) : ViewModelProvider.Factory {
    private val appContext = context.applicationContext
    private val repository by lazy {
        ReceiptRepository(AppDatabase.getInstance(appContext).receiptDao())
    }
    private val scanner by lazy {
        GeminiNanoReceiptExtractor(appContext)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(ShoppingListViewModel::class.java) ->
                ShoppingListViewModel(repository) as T
            modelClass.isAssignableFrom(ReceiptsViewModel::class.java) ->
                ReceiptsViewModel(repository) as T
            modelClass.isAssignableFrom(ScanReceiptViewModel::class.java) ->
                ScanReceiptViewModel(repository, scanner) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
