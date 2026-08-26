package com.tnovoselec.beautifulweather.api;

import com.tnovoselec.beautifulweather.api.model.HourlyForecast;

import android.location.Location;

import rx.Observable;

public class WeatherService {

  private WeatherApi weatherApi;

  public WeatherService(WeatherApi weatherApi) {
    this.weatherApi = weatherApi;
  }

  public Observable<HourlyForecast> getForecast(Location location) {
    return weatherApi.getForecast(location.getLatitude(), location.getLongitude());
  }

}
