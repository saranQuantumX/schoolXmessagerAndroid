package com.schoolx.schoolxmessenger.feature.auth

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.Country
import com.schoolx.schoolxmessenger.databinding.ItemCountryBinding

class CountryAdapter(
    private var countries: List<Country>,
    private var selectedCountry: Country?,
    private val onCountrySelected: (Country) -> Unit
) : RecyclerView.Adapter<CountryAdapter.CountryViewHolder>() {

    fun updateList(newList: List<Country>, selected: Country?) {
        countries = newList
        selectedCountry = selected
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CountryViewHolder {
        val binding = ItemCountryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return CountryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: CountryViewHolder, position: Int) {
        holder.bind(countries[position])
    }

    override fun getItemCount(): Int = countries.size

    inner class CountryViewHolder(private val binding: ItemCountryBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(country: Country) {
            binding.flagEmoji.text = country.flag
            binding.countryName.text = country.name
            binding.countryCode.text = country.dialCode

            val isSelected = selectedCountry?.code == country.code
            binding.radioIcon.setImageResource(
                if (isSelected) R.drawable.ic_radio_checked else R.drawable.ic_radio_unchecked
            )

            binding.root.setOnClickListener {
                selectedCountry = country
                notifyDataSetChanged()
                onCountrySelected(country)
            }
        }
    }
}
