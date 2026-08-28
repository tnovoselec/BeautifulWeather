package com.tnovoselec.beautifulweather.ui;


import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;

import com.tnovoselec.beautifulweather.ui.view.DaySectionView;

import java.util.List;

public class SectionChoreographer {

  private static final String TAG = SectionChoreographer.class.getSimpleName();

  private static final int DEFAULT_SELECTION = 0;
  private static final int DELAY_INTERVAL = 250;

  /** The sections that stay collapsed, sharing the half of the container below the selected one. */
  private static final int COLLAPSED_SECTIONS = 3;

  private final List<DaySectionView> daySectionViews;

  private final ViewGroup mainContainer;

  private int currentSelection = DEFAULT_SELECTION;

  private Handler handler = new Handler();

  private boolean initialized;

  private int sectionHeight;

  public SectionChoreographer(ViewGroup mainContainer, List<DaySectionView> daySectionViews) {
    this.mainContainer = mainContainer;
    this.daySectionViews = daySectionViews;
  }

  public void initialize() {
    if (daySectionViews.isEmpty() || initialized) {
      return;
    }

    initialized = true;

    // Sections are sized from the container rather than the display, and re-laid out whenever it
    // changes height, so rotation and multi-window or freeform resizes stay correct. API 36
    // ignores orientation and resizability restrictions on large screens, so the window can
    // change size at any time.
    mainContainer.addOnLayoutChangeListener(
        (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
          if (bottom - top != oldBottom - oldTop) {
            setUpChildren(bottom - top);
          }
        });

    if (mainContainer.getHeight() > 0) {
      setUpChildren(mainContainer.getHeight());
    }
  }

  private void setUpChildren(int containerHeight) {
    sectionHeight = containerHeight / 2;

    for (int i = 0; i < daySectionViews.size(); i++) {
      DaySectionView daySectionView = daySectionViews.get(i);

      ViewGroup.LayoutParams params = daySectionView.getLayoutParams();
      params.height = sectionHeight;
      daySectionView.setLayoutParams(params);

      daySectionView.animate().cancel();
      daySectionView.setTranslationY(translationFor(i));

      if (i != currentSelection) {
        daySectionView.hideIcon();
        daySectionView.hideDataContainer();
      }
    }
  }

  /**
   * The selected section fills the upper half of the container and the rest collapse into equal
   * strips below it, keeping their order.
   */
  private float translationFor(int index) {
    int steps = index <= currentSelection ? index : index + COLLAPSED_SECTIONS - 1;
    return steps * sectionHeight / (float) COLLAPSED_SECTIONS;
  }

  public void onSectionClicked(View view) {
    DaySectionView sectionView = (DaySectionView) view;
    final int index = daySectionViews.indexOf(sectionView);

    if (index == currentSelection || sectionHeight == 0) {
      return;
    }

    final int previousSelection = currentSelection;
    currentSelection = index;
    shift();

    daySectionViews.get(previousSelection).animateIcon(index < previousSelection, true);
    handler.postDelayed(
        () -> daySectionViews.get(index).animateIcon(index < previousSelection, false), DELAY_INTERVAL);

    handler.postDelayed(() -> {
      daySectionViews.get(index).animateDataContainer();
      daySectionViews.get(previousSelection).hideDataContainer();
    }, 2 * DELAY_INTERVAL);
  }

  private void shift() {
    for (int i = 0; i < daySectionViews.size(); i++) {
      daySectionViews.get(i)
          .animate()
          .translationY(translationFor(i))
          .setInterpolator(new AccelerateDecelerateInterpolator())
          .setDuration(2 * DELAY_INTERVAL);
    }
  }
}
