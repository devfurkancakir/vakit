package com.vakit.app

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val io = Executors.newSingleThreadExecutor()
    private lateinit var store: Store

    private lateinit var countrySpinner: Spinner
    private lateinit var citySpinner: Spinner
    private lateinit var districtSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var qiblaText: TextView
    private lateinit var exactBox: View
    private lateinit var notifySwitch: Switch

    private var countries = emptyList<Diyanet.Item>()
    private var cities = emptyList<Diyanet.Item>()
    private var districts = emptyList<Diyanet.Item>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Uygulamaya ayrı dil seçildiğinde çalışan süreçte varsayılan dil eski kalabiliyor; büyük harfli
        // düğmeler onu kullandığı için İngilizcede "TİMES" çıkıyordu. Görünümler kurulmadan uygulamanın diline çekilir.
        LocaleList.setDefault(resources.configuration.locales)
        setContentView(R.layout.activity_main)
        store = Store(this)

        countrySpinner = findViewById(R.id.country)
        citySpinner = findViewById(R.id.city)
        districtSpinner = findViewById(R.id.district)
        statusText = findViewById(R.id.status)
        qiblaText = findViewById(R.id.qibla)
        exactBox = findViewById(R.id.exact_box)
        notifySwitch = findViewById(R.id.notify)

        countrySpinner.onItemSelectedListener = onSelect { countries.getOrNull(it)?.let { c -> loadCities(c.id) } }
        citySpinner.onItemSelectedListener = onSelect { i ->
            val country = countries.getOrNull(countrySpinner.selectedItemPosition) ?: return@onSelect
            cities.getOrNull(i)?.let { c -> loadDistricts(country.id, c.id) }
        }

        findViewById<Button>(R.id.save).setOnClickListener { save() }
        findViewById<Button>(R.id.locate).setOnClickListener { locate() }
        findViewById<Button>(R.id.exact).setOnClickListener {
            if (Build.VERSION.SDK_INT >= 31) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }
        // Tıklamada düğme zaten yeni durumuna geçmiş olur; render() ile ayarlamak bunu tetiklemez.
        notifySwitch.setOnClickListener { setNotify(notifySwitch.isChecked) }
        findViewById<Button>(R.id.pin_big).setOnClickListener { pin(PrayerBigWidget::class.java) }
        findViewById<Button>(R.id.pin_qibla).setOnClickListener { pin(QiblaWidget::class.java) }

        loadCountries()
    }

    override fun onResume() {
        super.onResume()
        render()
        // İzin ekranından dönülmüş olabilir: alarmı uygun türle yeniden kur.
        PrayerUpdater.updateAll(this)
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    // ---- İlçe seçimi -------------------------------------------------------------------------

    private fun loadCountries() = background({ Diyanet.countries(turkish) }) { list ->
        countries = list
        countrySpinner.adapter = adapterOf(list)
        countrySpinner.setSelection(indexOf(list, store.place()?.countryId ?: Diyanet.TURKEY_ID))
    }

    private fun loadCities(countryId: String) = background({ Diyanet.cities(countryId, turkish) }) { list ->
        cities = list
        citySpinner.adapter = adapterOf(list)
        citySpinner.setSelection(indexOf(list, store.place()?.cityId))
        if (list.isEmpty()) {
            districts = emptyList()
            districtSpinner.adapter = adapterOf(districts)
        }
    }

    private fun loadDistricts(countryId: String, cityId: String) =
        background({ Diyanet.districts(countryId, cityId, turkish) }) { list ->
        districts = list
        districtSpinner.adapter = adapterOf(list)
        districtSpinner.setSelection(indexOf(list, store.place()?.districtId))
    }

    private fun save() {
        val country = countries.getOrNull(countrySpinner.selectedItemPosition)
        val city = cities.getOrNull(citySpinner.selectedItemPosition)
        val district = districts.getOrNull(districtSpinner.selectedItemPosition)
        if (country == null || city == null || district == null) {
            toast(getString(R.string.toast_pick_district))
            return
        }
        store.savePlace(Store.Place(country.id, city.id, district.id, district.name))
        statusText.setText(R.string.status_downloading)
        background(
            work = { FetchJob.refresh(applicationContext) },
            onError = {
                FetchJob.schedule(applicationContext) // internet gelince kendisi dener
                render()
            },
        ) {
            render()
            toast(getString(R.string.toast_saved))
        }
    }

    // ---- Kilit ekranı geri sayımı ------------------------------------------------------------

    private fun setNotify(on: Boolean) {
        if (on && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifySwitch.isChecked = false // izin gelince açılır
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
            return
        }
        store.countdownNotification = on
        if (on && !getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
            openNotificationSettings()
        }
        PrayerUpdater.updateAll(this)
        render()
    }

    private fun openNotificationSettings() {
        toast(getString(R.string.toast_allow_notifications))
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
        )
    }

    // ---- Kıble için konum --------------------------------------------------------------------

    private fun locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION)
            return
        }
        val lm = getSystemService(LocationManager::class.java)

        // Önce sistemde zaten duran son konum: pil maliyeti sıfır.
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        val last = candidates
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 24 * 60 * 60 * 1000L) {
            onLocation(last)
            return
        }

        val provider = when {
            Build.VERSION.SDK_INT >= 31 && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) ->
                LocationManager.FUSED_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> {
                toast(getString(R.string.toast_location_off))
                return
            }
        }
        qiblaText.setText(R.string.status_locating)
        if (Build.VERSION.SDK_INT >= 30) {
            lm.getCurrentLocation(provider, null, mainExecutor) { loc ->
                if (loc != null) onLocation(loc) else {
                    toast(getString(R.string.toast_location_failed))
                    render()
                }
            }
        } else {
            // Eski sürümlerde arayüzün tüm metodları soyut: hepsini açıkça yaz.
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) = onLocation(location)

                @Deprecated("API 29")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        }
    }

    private fun onLocation(location: Location) {
        if (isDestroyed) return
        store.saveLocation(location.latitude, location.longitude)
        render()
        QiblaWidget.refresh(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            REQ_LOCATION -> if (granted) locate()
            REQ_NOTIFY -> when {
                granted -> setNotify(true)
                // Sistem artık sormuyor (iki kez reddedildi): tek yol ayarlar.
                Build.VERSION.SDK_INT >= 33 &&
                    !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) ->
                    openNotificationSettings()
                else -> toast(getString(R.string.toast_notification_denied))
            }
        }
    }

    // ---- Yardımcılar -------------------------------------------------------------------------

    private fun render() {
        val place = store.place()
        val last = store.lastDate()
        statusText.text = when {
            place == null -> getString(R.string.status_no_place)
            last == null -> getString(R.string.status_not_downloaded, place.label)
            else -> getString(R.string.status_saved_until, place.label, Labels.dayMonthYear(this, last))
        }

        val loc = store.location()
        qiblaText.text = if (loc == null) {
            getString(R.string.qibla_no_location)
        } else {
            getString(R.string.qibla_bearing, Qibla.bearing(loc[0], loc[1]))
        }

        val needExact = Build.VERSION.SDK_INT >= 31 &&
            !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        exactBox.visibility = if (needExact) View.VISIBLE else View.GONE

        notifySwitch.isChecked = store.countdownNotification &&
            getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }

    private fun pin(cls: Class<*>) {
        val mgr = getSystemService(AppWidgetManager::class.java)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, cls), null, null)
        } else {
            toast(getString(R.string.toast_pin_manual))
        }
    }

    private fun <T> background(work: () -> T, onError: (Throwable) -> Unit = {}, done: (T) -> Unit) {
        io.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                result
                    .onSuccess(done)
                    .onFailure {
                        toast(getString(R.string.toast_connection_error, it.message ?: it.javaClass.simpleName))
                        onError(it)
                    }
            }
        }
    }

    private fun adapterOf(list: List<Diyanet.Item>) =
        ArrayAdapter(this, android.R.layout.simple_spinner_item, list).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

    private fun indexOf(list: List<Diyanet.Item>, id: String?) = list.indexOfFirst { it.id == id }.coerceAtLeast(0)

    private fun onSelect(block: (Int) -> Unit) = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = block(position)
        override fun onNothingSelected(parent: AdapterView<*>?) = Unit
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    /** Yer adları uygulamanın diline göre: Türkçeyse API'nin Türkçe adları, değilse İngilizceleri. */
    private val turkish get() = Labels.isTurkish(this)

    private companion object {
        const val REQ_LOCATION = 1
        const val REQ_NOTIFY = 2
    }
}
