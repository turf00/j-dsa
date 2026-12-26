package com.turf00.collections;

import java.util.ArrayList;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

@SuppressWarnings("unused")
public class SegmentedArrayListBenchmark {
  private static final int SEGMENT_SIZE = 1024;
  private static final Object ELEMENT = new Object();

  @State(Scope.Thread)
  public static class GrowthState {
    @Param({"1025", "16385", "262145"})
    public int size;
  }

  @State(Scope.Thread)
  public static class IterationState {
    @Param({"512", "16385", "262145"})
    public int size;

    private ArrayList<Integer> arrayList;
    private SegmentedArrayList<Integer> segmentedList;

    @Setup
    public void populateLists() {
      arrayList = new ArrayList<>(size);
      segmentedList = new SegmentedArrayList<>(SEGMENT_SIZE);
      for (int i = 0; i < size; i++) {
        final Integer value = i;
        arrayList.add(value);
        segmentedList.add(value);
      }
    }
  }

  @Benchmark
  public ArrayList<Object> growArrayList(final GrowthState state) {
    final ArrayList<Object> list = new ArrayList<>();
    for (int i = 0; i < state.size; i++) {
      list.add(ELEMENT);
    }
    return list;
  }

  @Benchmark
  public SegmentedArrayList<Object> growSegmentedArrayList(final GrowthState state) {
    final SegmentedArrayList<Object> list = new SegmentedArrayList<>(SEGMENT_SIZE);
    for (int i = 0; i < state.size; i++) {
      list.add(ELEMENT);
    }
    return list;
  }

  @Benchmark
  public long iterateArrayList(final IterationState state) {
    long sum = 0;
    for (final int value : state.arrayList) {
      sum += value;
    }
    return sum;
  }

  @Benchmark
  public long iterateSegmentedArrayList(final IterationState state) {
    long sum = 0;
    for (final int value : state.segmentedList) {
      sum += value;
    }
    return sum;
  }
}
