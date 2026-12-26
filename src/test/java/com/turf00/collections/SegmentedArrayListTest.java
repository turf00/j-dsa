package com.turf00.collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.AbstractCollection;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Tests {@link SegmentedArrayList} */
final class SegmentedArrayListTest {

  @Test
  void constructors_validate_arguments_and_start_empty() {
    // GIVEN a positive segment size for testing different capacity limits
    final int rowSize = 3;

    // WHEN lists are created with default, unlimited, and bounded capacities
    final SegmentedArrayList<Object> defaultMaximum = new SegmentedArrayList<>(2);
    final SegmentedArrayList<Object> unbounded = new SegmentedArrayList<>(rowSize, -1);
    final SegmentedArrayList<Object> oneRow = new SegmentedArrayList<>(rowSize, 3);
    final SegmentedArrayList<Object> multipleRows = new SegmentedArrayList<>(rowSize, 5);

    // THEN valid configurations start empty and invalid sizes or limits are rejected
    assertThat(defaultMaximum).isEmpty();
    assertThat(unbounded).isEmpty();
    assertThat(oneRow).isEmpty();
    assertThat(multipleRows).isEmpty();
    assertThatThrownBy(() -> new SegmentedArrayList<>(0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SegmentedArrayList<>(-2, 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SegmentedArrayList<>(2, -2))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SegmentedArrayList<>(3, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SegmentedArrayList<>(3, 2))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void get_and_set_cross_rows_and_accept_null() {
    // GIVEN a list containing a null in the first segment and values in later segments
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
    list.add("a");
    list.add(null);
    list.add("c");
    list.add("d");
    list.add("e");

    assertThat(list).containsExactly("a", null, "c", "d", "e");
    assertThat(list.size()).isEqualTo(5);

    // WHEN values in two different segments are replaced and a replacement is read back
    final String previousValue = list.set(2, "changed");
    final String changedValue = list.get(2);
    final String previousNull = list.set(1, "b");

    // THEN the old values are returned, the replacements are visible, and bad indexes are rejected
    assertThat(previousValue).isEqualTo("c");
    assertThat(changedValue).isEqualTo("changed");
    assertThat(previousNull).isNull();
    assertThat(list).containsExactly("a", "b", "changed", "d", "e");
    assertThatThrownBy(() -> list.get(-1)).isInstanceOf(IndexOutOfBoundsException.class);
    assertThatThrownBy(() -> list.get(5)).isInstanceOf(IndexOutOfBoundsException.class);
    assertThatThrownBy(() -> list.set(5, "x")).isInstanceOf(IndexOutOfBoundsException.class);
  }

  @ParameterizedTest(name = "rowSize={0}")
  @ValueSource(ints = {1, 2, 4, 8, 3, 5, 6, 1024, 1000})
  void indexed_and_bulk_mutations_match_array_list_across_rows(final int rowSize) {
    // GIVEN empty segmented and standard lists to compare at the configured segment size
    final SegmentedArrayList<Integer> actual = new SegmentedArrayList<>(rowSize);
    final List<Integer> expected = new ArrayList<>();
    for (int value = 0; value < 40; value++) {
      final int position =
          value % 3 == 0 ? 0 : value % 3 == 1 ? expected.size() / 2 : expected.size();

      // WHEN the same value is inserted at the front, middle, or end of both lists
      actual.add(position, value);
      expected.add(position, value);

      // THEN both lists contain the same elements in order after each insertion
      assertThat(actual).containsExactlyElementsOf(expected);
    }
    for (int index = 0; index < expected.size(); index++) {
      assertThat(actual.get(index)).isEqualTo(expected.get(index));
      assertThat(actual.set(index, -index)).isEqualTo(expected.set(index, -index));
    }
    assertThat(actual).containsExactlyElementsOf(expected);
    assertThat(actual.addAll(2, List.of(90, 91, 92))).isTrue();
    expected.addAll(2, List.of(90, 91, 92));
    assertThat(actual).containsExactlyElementsOf(expected);
    for (int i = 0; i < 20; i++) {
      final int position = expected.size() / 3;
      assertThat(actual.remove(position)).isEqualTo(expected.remove(position));
      assertThat(actual).containsExactlyElementsOf(expected);
    }
    assertThat(actual.addAll(actual)).isTrue();
    expected.addAll(new ArrayList<>(expected));
    assertThat(actual).containsExactlyElementsOf(expected);
    assertThat(actual.addAll(List.of())).isFalse();
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4})
  void optimised_add_all_appends_across_segments_using_only_the_source_iterator(final int rowSize) {
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(rowSize);
    list.add("a");
    final Iterator<String> previousIterator = list.iterator();
    final List<String> values = Arrays.asList("b", null, "d", "e", "b");
    final AbstractCollection<String> source =
        new AbstractCollection<>() {
          @Override
          public Iterator<String> iterator() {
            return values.iterator();
          }

          @Override
          public int size() {
            throw new AssertionError("The caller already supplied the size");
          }

          @Override
          public Object[] toArray() {
            throw new AssertionError("The source should not be copied");
          }
        };

    assertThat(list.addAllOptimised(source, values.size())).isTrue();

    assertThat(list).containsExactly("a", "b", null, "d", "e", "b");
    assertThatThrownBy(previousIterator::next).isInstanceOf(ConcurrentModificationException.class);
  }

  @Test
  void optimised_add_all_can_append_the_list_itself_and_its_view() {
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
    list.addAll(List.of("a", "b", "c"));

    assertThat(list.addAllOptimised(list, 3)).isTrue();
    assertThat(list).containsExactly("a", "b", "c", "a", "b", "c");
    assertThat(list.addAllOptimised(list.subList(1, 4), 3)).isTrue();
    assertThat(list).containsExactly("a", "b", "c", "a", "b", "c", "b", "c", "a");
  }

  @Test
  void optimised_add_all_checks_count_and_capacity_without_changing_contents_on_failure() {
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2, 4);
    list.add("a");
    final Iterator<String> iterator = list.iterator();

    assertThat(list.addAllOptimised(List.of(), 0)).isFalse();
    assertThatThrownBy(() -> list.addAllOptimised(List.of(), -1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> list.addAllOptimised(List.of("x"), 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> list.addAllOptimised(List.of("x", "y"), 3))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> list.addAllOptimised(List.of("x", "y", "z"), 2))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> list.addAllOptimised(List.of("b", "c", "d", "e"), 4))
        .isInstanceOf(IllegalStateException.class);

    assertThat(list).containsExactly("a");
    assertThat(list.elements[0][1]).isNull();
    assertThat(list.elements[1]).containsOnlyNulls();
    assertThat(iterator.next()).isEqualTo("a");
    assertThat(list.addAllOptimised(List.of("b", "c", "d"), 3)).isTrue();
    assertThat(list).containsExactly("a", "b", "c", "d");
  }

  @Test
  void optimised_add_all_clears_staged_elements_if_the_source_throws() {
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
    list.add("a");
    final List<String> view = list.subList(0, 1);
    final IllegalStateException failure = new IllegalStateException("Source read failed");
    final List<String> source =
        new AbstractList<>() {
          @Override
          public String get(final int index) {
            if (index == 1) {
              throw failure;
            }
            return "b";
          }

          @Override
          public int size() {
            return 2;
          }
        };

    assertThatThrownBy(() -> list.addAllOptimised(source, 2)).isSameAs(failure);

    assertThat(list).containsExactly("a");
    assertThat(view).containsExactly("a");
    assertThat(list.elements[0][1]).isNull();
    assertThat(list.addAllOptimised(List.of("c", "d"), 2)).isTrue();
    assertThat(list).containsExactly("a", "c", "d");
  }

  @Test
  void bounded_list_rejects_oversized_inserts_and_can_reuse_freed_capacity() {
    // GIVEN a bounded list that rejects inserts exceeding its maximum and is now full
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2, 3);
    assertThat(list.addAll(List.of("a", "b"))).isTrue();
    assertThatThrownBy(() -> list.addAll(1, List.of("x", "y")))
        .isInstanceOf(IllegalStateException.class);
    assertThat(list).containsExactly("a", "b");
    list.add(1, "c");
    assertThatThrownBy(() -> list.add("d")).isInstanceOf(IllegalStateException.class);
    assertThat(list).containsExactly("a", "c", "b");

    // WHEN the middle element is removed
    final String removed = list.remove(1);

    // THEN later elements shift left, the vacated slot is cleared, and another element fits
    assertThat(removed).isEqualTo("c");
    assertThat(list.elements[0][1]).isEqualTo("b");
    assertThat(list.elements[1][0]).isNull();
    assertThat(list.add("d")).isTrue();
    assertThat(list).containsExactly("a", "b", "d");
  }

  @Test
  void maximum_equal_to_array_size_allows_one_full_row() {
    // GIVEN an empty list whose maximum capacity is exactly one segment
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(3, 3);
    assertThat(list.addAll(List.of())).isFalse();

    // WHEN enough elements are added to fill the segment
    final boolean added = list.addAll(List.of("a", "b", "c"));

    // THEN the full segment is accepted and one more element is rejected
    assertThat(added).isTrue();
    assertThatThrownBy(() -> list.add("d")).isInstanceOf(IllegalStateException.class);
    assertThat(list).containsExactly("a", "b", "c");
  }

  @Test
  void trimming_releases_unused_rows_and_outer_slots_without_invalidating_views() {
    // GIVEN a list with spare storage, an iterator, and a sublist after tail removals
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2, 7);
    for (final String value : List.of("a", "b", "c", "d", "e")) {
      list.add(value);
    }
    assertThat(list.elements.length).isGreaterThan(3);
    list.remove(4);
    list.remove(3);
    final Iterator<String> iterator = list.iterator();
    final List<String> subList = list.subList(1, 3);

    // WHEN the list is trimmed to size
    list.trimToSize();

    // THEN only the needed segments remain, the iterator and sublist still work,
    // and the list can regrow
    assertThat(list.elements.length).isEqualTo(2);
    assertThat(list).containsExactly("a", "b", "c");
    assertThat(iterator.next()).isEqualTo("a");
    assertThat(subList).containsExactly("b", "c");
    assertThat(list.elements[1][1]).isNull();
    list.trimToSize();
    assertThat(list.elements.length).isEqualTo(2);
    list.add("d");
    list.addAll(List.of("e", "f", "g"));
    assertThat(list).containsExactly("a", "b", "c", "d", "e", "f", "g");
    assertThatThrownBy(() -> list.add("h")).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void empty_trim_releases_all_rows_and_allows_regrowth() {
    // GIVEN a list that was populated and then cleared
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
    list.addAll(List.of("a", "b", "c"));
    list.clear();

    // WHEN the empty list is trimmed
    list.trimToSize();

    // THEN no backing segments remain, another trim is harmless, and the list can regrow
    assertThat(list.elements).isEmpty();
    list.trimToSize();
    assertThat(list.elements).isEmpty();
    list.add("d");
    assertThat(list).containsExactly("d");
    assertThat(list.elements.length).isEqualTo(1);
  }

  @ParameterizedTest(name = "rowSize={0}")
  @ValueSource(ints = {1, 2, 3, 8, 1000, 1024})
  void clearing_ranges_matches_array_list_and_releases_references(final int rowSize) {
    // GIVEN matching segmented and standard lists populated across several segments
    final SegmentedArrayList<Integer> actual = new SegmentedArrayList<>(rowSize);
    final List<Integer> expected = new ArrayList<>();
    for (int i = 0; i < rowSize * 3 + 2; i++) {
      actual.add(i);
      expected.add(i);
    }

    // WHEN the same range spanning several segments is cleared from both lists
    actual.subList(1, rowSize * 2 + 1).clear();
    expected.subList(1, rowSize * 2 + 1).clear();

    // THEN the remaining elements match and the vacated backing slots hold no references
    assertThat(actual).containsExactlyElementsOf(expected);
    for (int i = actual.size(); i < rowSize * 3 + 2; i++) {
      assertThat(actual.elements[i / rowSize][i % rowSize]).isNull();
    }

    final Iterator<Integer> iterator = actual.iterator();
    actual.subList(1, 1).clear();
    assertThat(iterator.next()).isEqualTo(expected.get(0));

    actual.clear();
    assertThat(actual).isEmpty();
    for (final Object[] row : actual.elements) {
      if (row != null) {
        assertThat(row).containsOnlyNulls();
      }
    }
    actual.add(42);
    assertThat(actual).containsExactly(42);
  }

  @ParameterizedTest(name = "rowSize={0}")
  @ValueSource(ints = {1, 2, 3, 8, 1000, 1024})
  void remove_range_directly_copies_across_rows_and_clears_vacated_slots(final int rowSize) {
    // GIVEN matching lists with several segments' worth of data and an existing segmented iterator
    final SegmentedArrayList<Integer> actual = new SegmentedArrayList<>(rowSize);
    final List<Integer> expected = new ArrayList<>();
    for (int i = 0; i < rowSize * 3 + 2; i++) {
      actual.add(i);
      expected.add(i);
    }

    final int fromIndex = rowSize - 1;
    final int toIndex = rowSize * 2 + 1;
    final Iterator<Integer> iterator = actual.iterator();

    // WHEN a range spanning segment boundaries is removed directly from the segmented list
    actual.removeRange(fromIndex, toIndex);
    expected.subList(fromIndex, toIndex).clear();

    // THEN the standard list gives the same result, vacated slots are cleared,
    // and the iterator fails fast
    assertThat(actual).containsExactlyElementsOf(expected);
    assertThatThrownBy(iterator::next).isInstanceOf(ConcurrentModificationException.class);
    for (int i = actual.size(); i < rowSize * 3 + 2; i++) {
      assertThat(actual.elements[i / rowSize][i % rowSize]).isNull();
    }

    final Iterator<Integer> unchangedIterator = actual.iterator();
    actual.removeRange(1, 1);
    assertThat(unchangedIterator.next()).isEqualTo(expected.get(0));
    assertThat(actual).containsExactlyElementsOf(expected);

    actual.removeRange(1, 2);
    expected.subList(1, 2).clear();
    assertThat(actual).containsExactlyElementsOf(expected);
    assertThat(actual.elements[actual.size() / rowSize][actual.size() % rowSize]).isNull();

    assertThatThrownBy(() -> actual.removeRange(-1, 1))
        .isInstanceOf(IndexOutOfBoundsException.class);
    assertThatThrownBy(() -> actual.removeRange(1, actual.size() + 1))
        .isInstanceOf(IndexOutOfBoundsException.class);
    assertThatThrownBy(() -> actual.removeRange(2, 1))
        .isInstanceOf(IndexOutOfBoundsException.class);
    assertThat(actual).containsExactlyElementsOf(expected);
  }

  @Test
  void clear_releases_elements_from_full_and_partially_filled_rows() {
    // GIVEN a list with both full segments and a partially filled last segment
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(3);
    list.addAll(List.of("a", "b", "c", "d", "e", "f", "g"));
    assertThat(list.elements.length).isGreaterThanOrEqualTo(3);
    assertThat(list.elements[2]).containsExactly("g", null, null);

    // WHEN the list is cleared
    list.clear();

    // THEN every backing slot is cleared and new elements can be added
    assertThat(list).isEmpty();
    for (final Object[] row : list.elements) {
      if (row != null) {
        assertThat(row).containsOnlyNulls();
      }
    }
    list.addAll(List.of("h", "i", "j", "k"));
    assertThat(list).containsExactly("h", "i", "j", "k");
  }

  @ParameterizedTest(name = "rowSize={0}, bounded={1}")
  @CsvSource({
    "1, false", "1, true", "2, false", "2, true", "4, false", "4, true",
    "8, false", "8, true", "3, false", "3, true", "5, false", "5, true",
    "6, false", "6, true", "1024, false", "1024, true", "1000, false", "1000, true"
  })
  void trimming_at_row_boundaries_and_regrowth_work_for_both_indexing_paths(
      final int rowSize, final boolean bounded) {
    // GIVEN two full segments at a power-of-two or non-power-of-two size, with or without a limit
    final SegmentedArrayList<Integer> list =
        new SegmentedArrayList<>(rowSize, bounded ? rowSize * 4 : -1);
    final List<Integer> expected = new ArrayList<>();
    for (int i = 0; i < rowSize * 2; i++) {
      list.add(i);
      expected.add(i);
    }

    // WHEN the list is trimmed at the segment boundary
    list.trimToSize();

    // THEN trimming retains both occupied segments and their contents,
    // and later appends can grow the list
    assertThat(list.elements.length).isEqualTo(2);
    assertThat(list).containsExactlyElementsOf(expected);

    list.add(99);
    expected.add(99);
    assertThat(list.elements[2][0]).isEqualTo(99);
    for (int i = 0; i < rowSize + 1; i++) {
      assertThat(list.remove(list.size() - 1)).isEqualTo(expected.remove(expected.size() - 1));
    }
    list.trimToSize();
    assertThat(list.elements.length).isEqualTo(1);
    assertThat(list).containsExactlyElementsOf(expected);

    list.clear();
    expected.clear();
    list.trimToSize();
    assertThat(list.elements).isEmpty();
    list.add(100);
    expected.add(100);
    assertThat(list).containsExactlyElementsOf(expected);
    if (bounded) {
      for (int i = list.size(); i < rowSize * 4; i++) {
        list.add(i);
      }
      assertThatThrownBy(() -> list.add(101)).isInstanceOf(IllegalStateException.class);
    }
  }

  @ParameterizedTest(name = "rowSize={0}, five full rows")
  @ValueSource(ints = {1024, 1000})
  void large_lists_match_array_list_across_five_rows(final int rowSize) {
    // GIVEN matching lists with five full segments' worth of values and updates at boundary indexes
    final SegmentedArrayList<Integer> actual = new SegmentedArrayList<>(rowSize);
    final List<Integer> expected = new ArrayList<>();
    for (int i = 0; i < rowSize * 5; i++) {
      actual.add(i);
      expected.add(i);
    }
    assertThat(actual.size()).isEqualTo(rowSize * 5);
    assertThat(actual.elements[4][rowSize - 1]).isEqualTo(rowSize * 5 - 1);
    for (final int index : new int[] {0, rowSize - 1, rowSize, 2 * rowSize, 5 * rowSize - 1}) {
      assertThat(actual.get(index)).isEqualTo(expected.get(index));
      assertThat(actual.set(index, -index)).isEqualTo(expected.set(index, -index));
    }
    assertThat(actual).containsExactlyElementsOf(expected);

    // WHEN both lists receive indexed inserts, a removal, and a bulk insert at boundary indexes
    actual.add(rowSize, -1);
    expected.add(rowSize, -1);
    assertThat(actual.remove(2 * rowSize)).isEqualTo(expected.remove(2 * rowSize));
    assertThat(actual.addAll(3 * rowSize, List.of(-2, -3, -4))).isTrue();
    expected.addAll(3 * rowSize, List.of(-2, -3, -4));

    // THEN the contents match after the mutations and continue to match after trimming and regrowth
    assertThat(actual).containsExactlyElementsOf(expected);

    actual.subList(actual.size() - rowSize - 4, actual.size()).clear();
    expected.subList(expected.size() - rowSize - 4, expected.size()).clear();
    actual.trimToSize();
    assertThat(actual.elements.length).isEqualTo(4);
    assertThat(actual).containsExactlyElementsOf(expected);

    assertThat(actual.addAll(List.of(-11, -12, -13))).isTrue();
    expected.addAll(List.of(-11, -12, -13));
    assertThat(actual.elements[4][0]).isEqualTo(-12);
    assertThat(actual).containsExactlyElementsOf(expected);
  }

  @Test
  void inherited_list_operations_behave_like_a_standard_mutable_list() {
    // GIVEN a list containing duplicate values and a null
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
    list.addAll(List.of("a", "b", "a", "c"));
    list.add(null);
    assertThat(list.contains("b")).isTrue();
    assertThat(list.containsAll(List.of("a", "c"))).isTrue();
    assertThat(list.indexOf("a")).isZero();
    assertThat(list.lastIndexOf("a")).isEqualTo(2);
    assertThat(list.indexOf(null)).isEqualTo(4);
    assertThat(list.toArray()).containsExactly("a", "b", "a", "c", null);
    assertThat(list.toArray(new String[0])).containsExactly("a", "b", "a", "c", null);
    assertThat(list).isEqualTo(new ArrayList<>(list));
    assertThat(list.hashCode()).isEqualTo(new ArrayList<>(list).hashCode());

    // WHEN a list iterator reads, replaces, inserts, and removes elements
    final ListIterator<String> iterator = list.listIterator(1);
    assertThat(iterator.next()).isEqualTo("b");
    iterator.set("changed");
    iterator.add("inserted");
    assertThat(iterator.previous()).isEqualTo("inserted");
    iterator.remove();

    // THEN the edits are visible in the list, and sublist and bulk operations update it as expected
    assertThat(list).containsExactly("a", "changed", "a", "c", null);

    final List<String> view = list.subList(1, 4);
    assertThat(view).containsExactly("changed", "a", "c");
    view.set(0, "b");
    assertThat(view.remove(1)).isEqualTo("a");
    view.add(1, "new");
    assertThat(list).containsExactly("a", "b", "new", "c", null);
    assertThat(list.removeAll(Arrays.asList("new", "c"))).isTrue();
    assertThat(list).containsExactly("a", "b", null);
    assertThat(list.retainAll(Arrays.asList("b"))).isTrue();
    assertThat(list).containsExactly("b");
    list.clear();
    assertThat(list).isEmpty();
  }

  @Test
  void all_insertion_paths_honor_maximum_and_failed_bulk_inserts_are_atomic() {
    // GIVEN a bounded list with one free slot, a sublist, and an iterator
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2, 4);
    list.addAll(List.of("a", "b", "c"));
    final List<String> view = list.subList(1, 3);
    final ListIterator<String> iterator = list.listIterator(1);

    // WHEN two elements are inserted by index, appended, or added through the sublist
    final Throwable indexedInsert = catchThrowable(() -> list.addAll(1, List.of("x", "y")));
    final Throwable append = catchThrowable(() -> list.addAll(List.of("x", "y")));
    final Throwable viewInsert = catchThrowable(() -> view.addAll(List.of("x", "y")));

    // THEN each oversized insert fails, the original contents remain, and existing views still work
    assertThat(indexedInsert).isInstanceOf(IllegalStateException.class);
    assertThat(append).isInstanceOf(IllegalStateException.class);
    assertThat(viewInsert).isInstanceOf(IllegalStateException.class);
    assertThat(list).containsExactly("a", "b", "c");
    assertThat(view).containsExactly("b", "c");
    assertThat(iterator.next()).isEqualTo("b");

    view.add(1, "d");
    assertThat(list).containsExactly("a", "b", "d", "c");
    assertThatThrownBy(() -> list.add("x")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> list.add(2, "x")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> list.listIterator().add("x"))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> view.add("x")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> view.addAll(List.of("x"))).isInstanceOf(IllegalStateException.class);
    assertThat(list.addAll(List.of())).isFalse();
    assertThat(list.set(2, "replacement")).isEqualTo("d");
    assertThat(list).containsExactly("a", "b", "replacement", "c");
  }

  @Test
  void invalid_mutation_indexes_fail_without_changing_list() {
    // GIVEN a list with one element
    final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
    list.add("a");

    // WHEN inserts or removals are attempted at indexes outside their valid ranges
    final Throwable negativeIndex = catchThrowable(() -> list.add(-1, "x"));
    final Throwable insertPastEnd = catchThrowable(() -> list.add(2, "x"));
    final Throwable bulkInsertPastEnd = catchThrowable(() -> list.addAll(2, List.of("x")));
    final Throwable removePastEnd = catchThrowable(() -> list.remove(1));

    // THEN every attempt throws IndexOutOfBoundsException and the list is unchanged
    assertThat(negativeIndex).isInstanceOf(IndexOutOfBoundsException.class);
    assertThat(insertPastEnd).isInstanceOf(IndexOutOfBoundsException.class);
    assertThat(bulkInsertPastEnd).isInstanceOf(IndexOutOfBoundsException.class);
    assertThat(removePastEnd).isInstanceOf(IndexOutOfBoundsException.class);
    assertThat(list).containsExactly("a");
  }

  @Nested
  final class IteratorTests {

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void traverses_segments_in_order_without_indexed_reads(final int rowSize) {
      // GIVEN a list spanning several segments whose get method fails if called
      final SegmentedArrayList<String> list =
          new SegmentedArrayList<>(rowSize) {
            @Override
            public String get(final int index) {
              throw new AssertionError("Iteration should read directly from segments");
            }
          };
      final List<String> expected = Arrays.asList("a", null, "c", "d", "e", "f");
      list.addAll(expected);
      list.trimToSize();
      final Iterator<String> iterator = list.iterator();

      for (final String element : expected) {
        assertThat(iterator.hasNext()).isTrue();

        // WHEN next is called for the next expected element
        final String actual = iterator.next();

        // THEN the expected element is returned without an indexed read
        assertThat(actual).isEqualTo(element);
      }
      assertThat(iterator.hasNext()).isFalse();
      assertThatThrownBy(iterator::next).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void empty_iterator_is_exhausted() {
      // GIVEN an empty segmented list
      final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);

      // WHEN an iterator is created
      final Iterator<String> iterator = list.iterator();

      // THEN hasNext returns false and next throws NoSuchElementException
      assertThat(iterator.hasNext()).isFalse();
      assertThatThrownBy(iterator::next).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void removal_continues_at_the_shifted_element_across_segment_boundaries() {
      // GIVEN an iterator that has just returned the last element of its first segment
      final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
      list.addAll(List.of("a", "b", "c", "d"));
      final Iterator<String> iterator = list.iterator();

      assertThatThrownBy(iterator::remove).isInstanceOf(IllegalStateException.class);
      assertThat(iterator.next()).isEqualTo("a");
      assertThat(iterator.next()).isEqualTo("b");

      // WHEN the iterator removes that element
      iterator.remove();

      // THEN iteration resumes at the shifted element, and remove requires another successful next
      assertThatThrownBy(iterator::remove).isInstanceOf(IllegalStateException.class);
      assertThat(iterator.next()).isEqualTo("c");
      assertThat(iterator.next()).isEqualTo("d");
      iterator.remove();
      assertThat(iterator.hasNext()).isFalse();
      assertThat(list).containsExactly("a", "c");
    }

    @Test
    void next_and_remove_fail_after_external_structural_change() {
      // GIVEN an iterator that has already returned one element
      final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
      list.addAll(List.of("a", "b"));
      final Iterator<String> iterator = list.iterator();
      assertThat(iterator.next()).isEqualTo("a");

      // WHEN an element is appended directly to the backing list
      list.add("c");

      // THEN both next and remove throw ConcurrentModificationException
      assertThatThrownBy(iterator::next).isInstanceOf(ConcurrentModificationException.class);
      assertThatThrownBy(iterator::remove).isInstanceOf(ConcurrentModificationException.class);
    }

    @Test
    void remaining_elements_reflect_replacement_and_survive_trimming() {
      // GIVEN a partially consumed iterator over a list with an unused segment
      final SegmentedArrayList<String> list = new SegmentedArrayList<>(2);
      list.addAll(List.of("a", "b", "c", "d", "e"));
      list.remove(4);
      final Iterator<String> iterator = list.iterator();
      assertThat(iterator.next()).isEqualTo("a");
      final List<String> remaining = new ArrayList<>();

      // WHEN a remaining value is replaced and the list is trimmed before iteration continues
      list.set(1, "changed");
      list.trimToSize();
      iterator.forEachRemaining(remaining::add);

      // THEN the iterator sees the replacement, returns the rest in order, and is exhausted
      assertThat(remaining).containsExactly("changed", "c", "d");
      assertThat(iterator.hasNext()).isFalse();
    }
  }
}
