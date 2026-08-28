package com.tnovoselec.beautifulweather.ui.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.View;

import com.tnovoselec.beautifulweather.R;
import com.tnovoselec.beautifulweather.ui.painter.IconPainter;
import com.tnovoselec.beautifulweather.ui.IconPainterFactory;
import com.tnovoselec.beautifulweather.ui.IconViewEnum;

public class WeatherIconView extends View {

  private IconPainter iconPainter;

  private int strokeColor;
  private int bgColor;
  private int width;
  private int height;

  public WeatherIconView(Context context, AttributeSet attrs) {
    this(context, attrs, 0);
  }

  public WeatherIconView(Context context, AttributeSet attrs, int defStyleAttr) {
    super(context, attrs, defStyleAttr);
    init(context, attrs);
  }

  private void init(Context context, AttributeSet attrs) {
    TypedArray typedArray = context.obtainStyledAttributes(attrs, R.styleable.WeatherIconView);
    strokeColor = typedArray.getColor(R.styleable.WeatherIconView_strokeColor, 0);
    if (strokeColor == 0) {
      strokeColor = Color.BLACK;
    }
    bgColor = typedArray.getColor(R.styleable.WeatherIconView_bgColor, 0);
    if (bgColor == 0) {
      bgColor = Color.TRANSPARENT;
    }
    typedArray.recycle();
  }


  @Override
  protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    this.width = w;
    this.height = h;
    // Sections are resized when the window changes, so the painter has to follow along or it
    // keeps drawing at the size it was given when the icon was set.
    if (iconPainter != null) {
      iconPainter.onSizeChanged(w, h, oldw, oldh);
    }
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    // Painters derive their geometry from the view size. At zero size the paths are degenerate,
    // and MoonPainter reads coordinates off a zero length path and throws.
    if (iconPainter == null || width == 0 || height == 0) {
      return;
    }
    iconPainter.paint(canvas);
    invalidate();
  }

  public void setIconViewEnum(IconViewEnum iconViewEnum) {
    iconPainter = IconPainterFactory.createPainter(iconViewEnum);
    iconPainter.init(strokeColor, bgColor);
    iconPainter.onSizeChanged(width, height, 0, 0);
    invalidate();
  }
}
