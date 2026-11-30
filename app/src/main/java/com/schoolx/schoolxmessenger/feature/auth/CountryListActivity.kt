package com.schoolx.schoolxmessenger.feature.auth

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.schoolx.schoolxmessenger.core.repository.SchoolXRepository
import com.schoolx.schoolxmessenger.core.service.Country
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.databinding.ActivityCountryListBinding
import kotlinx.coroutines.launch

class CountryListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCountryListBinding
    private val repository = SchoolXRepository()
    private var allCountries: List<Country> = emptyList()
    private var selectedCountry: Country? = null
    private lateinit var adapter: CountryAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCountryListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, binding.topBar, lightStatusBar = true)

        selectedCountry = SessionManager.selectedCountry

        setupRecyclerView()
        setupListeners()
        loadCountries()
    }

    private fun setupRecyclerView() {
        adapter = CountryAdapter(emptyList(), selectedCountry) { country ->
            selectedCountry = country
            binding.continueButton.isEnabled = true
        }
        binding.countryRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.countryRecyclerView.adapter = adapter
    }

    private fun setupListeners() {
        binding.searchEditText.doAfterTextChanged { text ->
            filterCountries(text?.toString().orEmpty())
        }

        binding.continueButton.setOnClickListener {
            selectedCountry?.let { country ->
                SessionManager.selectedCountry = country
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }
        }
    }

    private fun loadCountries() {
        lifecycleScope.launch {
            val result = repository.getCountryList()
            allCountries = result.getOrDefault(emptyList())
            if (selectedCountry == null) {
                selectedCountry = allCountries.firstOrNull { it.code == "+91" } ?: allCountries.firstOrNull()
            }
            adapter.updateList(allCountries, selectedCountry)
            binding.continueButton.isEnabled = selectedCountry != null
        }
    }

    private fun filterCountries(query: String) {
        val trimmed = query.trim().lowercase()
        val filtered = if (trimmed.isEmpty()) {
            allCountries
        } else {
            allCountries.filter {
                it.name.lowercase().contains(trimmed) || it.code.lowercase().contains(trimmed)
            }
        }
        adapter.updateList(filtered, selectedCountry)
    }
}
