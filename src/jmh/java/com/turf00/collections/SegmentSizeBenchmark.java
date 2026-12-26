package com.turf00.collections;

import java.util.Random;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * Compares 1,000- and 1,024-slot segments in {@link SegmentedArrayList} across several list sizes.
 * The growth benchmark measures append time and, with the GC profiler, total allocation while
 * building a list. The random access benchmark measures time per indexed read from a prebuilt list,
 * using the same precomputed index sequence for both segment sizes.
 */
@SuppressWarnings("unused")
public class SegmentSizeBenchmark {
  private static final int READS_PER_INVOCATION = 4096;
  private static final Object ELEMENT = new Object();

  @State(Scope.Thread)
  public static class ListParameters {
    @Param({"1000", "1024"})
    public int segmentSize;

    @Param({"1000", "1024", "262145"})
    public int listSize;
  }

  @State(Scope.Thread)
  public static class AccessState extends ListParameters {
    private SegmentedArrayList<Integer> list;
    private int[] indices;

    @Setup
    public void prepareReads() {
      list = new SegmentedArrayList<>(segmentSize);
      for (int i = 0; i < listSize; i++) {
        list.add(i);
      }

      // Both segment sizes use the same access sequence for a given list size.
      final Random random = new Random(42);
      indices = new int[READS_PER_INVOCATION];
      for (int i = 0; i < indices.length; i++) {
        indices[i] = random.nextInt(listSize);
      }
    }
  }

  @Benchmark
  public SegmentedArrayList<Object> grow(final ListParameters parameters) {
    final SegmentedArrayList<Object> list = new SegmentedArrayList<>(parameters.segmentSize);
    for (int i = 0; i < parameters.listSize; i++) {
      list.add(ELEMENT);
    }
    return list;
  }

  @Benchmark
  @OperationsPerInvocation(READS_PER_INVOCATION)
  public long randomGet(final AccessState state) {
    long sum = 0;
    for (final int index : state.indices) {
      sum += state.list.get(index);
    }
    return sum;
  }
}
