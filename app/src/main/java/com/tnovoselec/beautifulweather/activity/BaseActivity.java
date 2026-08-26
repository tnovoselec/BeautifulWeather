package com.tnovoselec.beautifulweather.activity;

import android.graphics.Color;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;

import com.tnovoselec.beautifulweather.BeautifulWeatherApplication;
import com.tnovoselec.beautifulweather.di.ActivityComponent;
import com.tnovoselec.beautifulweather.di.ComponentFactory;
import com.tnovoselec.beautifulweather.di.ComponentProvider;

public abstract class BaseActivity extends AppCompatActivity implements ComponentProvider<ActivityComponent> {

  private ActivityComponent activityComponent;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    // API 36 enforces edge-to-edge; enabling it here makes the layout behave the same way
    // down to minSdk. The app has no dark theme, so auto styling would pick the wrong icons
    // when the system is in dark mode: the status bar starts on the light loader background
    // (MainActivity restyles it once the forecast colours are known) and the navigation bar
    // always sits on the black city name bar.
    EdgeToEdge.enable(this,
        SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK),
        SystemBarStyle.dark(Color.TRANSPARENT));
    super.onCreate(savedInstanceState);
    injectMe();
  }

  @Override
  public ActivityComponent getComponent() {
        /*
            This can happen when system kills activity. In that case all components depending on
            this one would crash. You can simulate this by checking
            Settings->Developer options->Don't keep activities
         */
    if (activityComponent == null) {
      activityComponent = ComponentFactory.createActivityComponent(this, (BeautifulWeatherApplication) getApplicationContext());
    }
    return activityComponent;
  }


  protected abstract void inject(ActivityComponent activityComponent);

  private void injectMe() {
    activityComponent = getComponent();
    inject(activityComponent);
  }
}
