package com.tnovoselec.beautifulweather.activity;

import static com.tnovoselec.beautifulweather.ui.IconViewEnum.SUN;

import java.util.Arrays;
import java.util.List;

import javax.inject.Inject;

import com.tnovoselec.beautifulweather.R;
import com.tnovoselec.beautifulweather.api.WeatherService;
import com.tnovoselec.beautifulweather.business.LocationDealer;
import com.tnovoselec.beautifulweather.business.ModelConverter;
import com.tnovoselec.beautifulweather.di.ActivityComponent;
import com.tnovoselec.beautifulweather.model.DayData;
import com.tnovoselec.beautifulweather.model.DaySectionData;
import com.tnovoselec.beautifulweather.ui.SectionChoreographer;
import com.tnovoselec.beautifulweather.ui.view.DaySectionView;
import com.tnovoselec.beautifulweather.ui.view.WeatherIconView;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import rx.Subscription;
import rx.android.schedulers.AndroidSchedulers;
import rx.schedulers.Schedulers;
import rx.subscriptions.CompositeSubscription;

public class MainActivity extends BaseActivity {

  private static final int LOCATION_PERMISSION_REQUEST = 123;

  /**
   * Luminance at which black and white have equal contrast against a background. Above it dark
   * status bar icons read better, below it light ones do.
   */
  private static final double LIGHT_ICON_LUMINANCE_THRESHOLD = 0.18;

  ViewGroup mainContainer;
  View forecastContainer;
  ViewGroup listContainer;
  DaySectionView firstView;
  DaySectionView secondView;
  DaySectionView thirdView;
  DaySectionView fourthView;
  View progressContainer;
  WeatherIconView loaderIcon;
  TextView cityName;

  @Inject
  WeatherService weatherService;

  @Inject
  LocationDealer locationDealer;

  private CompositeSubscription subscriptions = new CompositeSubscription();

  private SectionChoreographer sectionChoreographer;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);
    mainContainer = findViewById(R.id.main_container);
    forecastContainer = findViewById(R.id.forecast_container);
    listContainer = findViewById(R.id.list_container);
    firstView = findViewById(R.id.first_view);
    secondView = findViewById(R.id.second_view);
    thirdView = findViewById(R.id.third_view);
    fourthView = findViewById(R.id.fourth_view);
    progressContainer = findViewById(R.id.progress_container);
    loaderIcon = findViewById(R.id.loader_icon);
    cityName = findViewById(R.id.city_name);

    applyWindowInsets();

    sectionChoreographer = new SectionChoreographer(listContainer,
        Arrays.asList(firstView, secondView, thirdView, fourthView));
    sectionChoreographer.initialize();


    firstView.setOnClickListener(view -> sectionChoreographer.onSectionClicked(view));
    secondView.setOnClickListener(view -> sectionChoreographer.onSectionClicked(view));
    thirdView.setOnClickListener(view -> sectionChoreographer.onSectionClicked(view));
    fourthView.setOnClickListener(view -> sectionChoreographer.onSectionClicked(view));
  }

  /**
   * Keeps the section colours and the city name bar drawing full bleed under the system bars,
   * while insetting their content so nothing is occluded.
   */
  private void applyWindowInsets() {
    final int cityNameBasePadding = cityName.getPaddingTop();

    ViewCompat.setOnApplyWindowInsetsListener(mainContainer, (view, windowInsets) -> {
      Insets bars = windowInsets.getInsets(
          WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

      // Padding never clips a view's background, so the section colours stay full bleed.
      // Only firstView takes the top inset: SectionChoreographer never translates it, so it
      // is always the section sitting behind the status bar.
      firstView.setPadding(bars.left, bars.top, bars.right, 0);
      secondView.setPadding(bars.left, 0, bars.right, 0);
      thirdView.setPadding(bars.left, 0, bars.right, 0);
      fourthView.setPadding(bars.left, 0, bars.right, 0);

      cityName.setPadding(cityNameBasePadding + bars.left, cityNameBasePadding,
          cityNameBasePadding + bars.right, cityNameBasePadding + bars.bottom);

      return windowInsets;
    });
  }

  /**
   * Under edge-to-edge the status bar sits on the first section, whose colour depends on which
   * part of the day the forecast starts with, so the icon appearance has to follow the data.
   */
  private void updateStatusBarAppearance(@ColorRes int sectionBackground) {
    int color = ContextCompat.getColor(this, sectionBackground);
    boolean useDarkIcons = ColorUtils.calculateLuminance(color) > LIGHT_ICON_LUMINANCE_THRESHOLD;
    WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
        .setAppearanceLightStatusBars(useDarkIcons);
  }

  @Override
  protected void inject(ActivityComponent activityComponent) {
    activityComponent.inject(this);
  }

  @Override
  protected void onResume() {
    super.onResume();
    subscriptions = new CompositeSubscription();
    loaderIcon.postDelayed(() -> loaderIcon.setIconViewEnum(SUN), 100);
    showProgress();
    getData();
  }

  private void getData() {
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        != PackageManager.PERMISSION_GRANTED) {

      ActivityCompat.requestPermissions(this, new String[] {Manifest.permission.ACCESS_FINE_LOCATION},
          LOCATION_PERMISSION_REQUEST);

    } else {
      Subscription subscription = locationDealer.getLocationUpdatesObservable()
          .flatMap(location -> weatherService.getForecast(location))
          .map(ModelConverter::fromHourlyForecast)
          .subscribeOn(Schedulers.io())
          .observeOn(AndroidSchedulers.mainThread())
          .subscribe(MainActivity.this::fillData, Throwable::printStackTrace);
      addSubscription(subscription);
    }

  }

  @Override
  protected void onPause() {
    super.onPause();
    subscriptions.unsubscribe();
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);

    if (requestCode == LOCATION_PERMISSION_REQUEST && grantResults.length > 0
        && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
      getData();
    } else {

      Toast.makeText(this, "No location, no app :( ", Toast.LENGTH_SHORT).show();
    }
  }

  private void fillData(DayData dayData) {
    List<DaySectionData> daySections = dayData.getDaySections();

    firstView.setDaySectionData(daySections.get(0));
    secondView.setDaySectionData(daySections.get(1));
    thirdView.setDaySectionData(daySections.get(2));
    fourthView.setDaySectionData(daySections.get(3));
    forecastContainer.setVisibility(View.VISIBLE);

    updateStatusBarAppearance(daySections.get(0).getBackground());

    cityName.setText(dayData.getCity().getName());

    hideProgress();
  }

  private void showProgress() {
    progressContainer
        .animate()
        .alpha(1)
        .setInterpolator(new DecelerateInterpolator())
        .withStartAction(() -> progressContainer.setVisibility(View.VISIBLE));
  }

  private void hideProgress() {
    progressContainer
        .animate()
        .alpha(0)
        .setInterpolator(new DecelerateInterpolator())
        .withEndAction(() -> progressContainer.setVisibility(View.GONE));
  }

  private void addSubscription(Subscription subscription) {
    if (subscriptions == null || subscriptions.isUnsubscribed()) {
      subscriptions = new CompositeSubscription();
    }
    subscriptions.add(subscription);
  }
}
