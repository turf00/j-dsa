package com.turf00.collections;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.Collection;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A mutable list backed by fixed-size array segments allocated as needed. It is best suited to
 * workloads that mostly append, iterate, or read by index. Growing the list does not copy existing
 * elements into a larger array, and indexed reads and updates take constant time. Insertions and
 * removals near the front or middle can take linear time because later elements must shift.
 *
 * <p>For frequent indexed access, prefer a power-of-two segment size, such as 1,024, so index
 * calculations use shifts and masks instead of division and remainder. Smaller segments can reduce
 * unused slots, especially for short lists. Larger segments need fewer backing arrays but can leave
 * more unused slots in the last segment. Call {@link #trimToSize()} to release whole segments that
 * are no longer needed after removals.
 *
 * @param <T> the element type
 */
public class SegmentedArrayList<T> extends AbstractList<T> {

  private static final Object[][] EMPTY = new Object[0][];
  private static final int NON_POWER_OF_TWO = -1;

  transient Object[][] elements;
  private final int sizePerArray;
  private final int segmentShift;
  private final int segmentMask;
  private final int maxSize;
  private int size;

  /**
   * Creates an empty list with no explicit size limit. Use this constructor when the list should
   * grow on demand without an application-defined cap.
   *
   * @param sizePerArray the positive number of slots per segment; prefer a power of two for
   *     frequent indexed access
   * @throws IllegalArgumentException if {@code sizePerArray} is not positive
   */
  public SegmentedArrayList(final int sizePerArray) {
    this(sizePerArray, -1);
  }

  /**
   * Creates an empty list with an optional limit on its element count. Use a positive limit when
   * additions must stop at a fixed size. The limit does not preallocate storage.
   *
   * @param sizePerArray the positive number of slots per segment; prefer a power of two for
   *     frequent indexed access
   * @param maxSize the maximum number of elements, at least {@code sizePerArray}, or {@code -1} for
   *     no explicit limit
   * @throws IllegalArgumentException if {@code sizePerArray} is not positive or {@code maxSize} is
   *     neither {@code -1} nor at least {@code sizePerArray}
   */
  public SegmentedArrayList(final int sizePerArray, final int maxSize) {
    if (sizePerArray <= 0 || (maxSize != -1 && maxSize < sizePerArray)) {
      throw new IllegalArgumentException("Invalid sizePerArray or maxSize");
    }
    this.elements = EMPTY;
    this.sizePerArray = sizePerArray;
    final boolean powerOfTwo = (sizePerArray & (sizePerArray - 1)) == 0;
    this.segmentShift = powerOfTwo ? Integer.numberOfTrailingZeros(sizePerArray) : NON_POWER_OF_TWO;
    this.segmentMask = powerOfTwo ? sizePerArray - 1 : NON_POWER_OF_TWO;
    this.maxSize = maxSize;
  }

  @Override
  public int size() {
    return size;
  }

  @Override
  public Iterator<T> iterator() {
    return new SegmentIterator();
  }

  @Override
  @SuppressWarnings("unchecked")
  public T get(final int index) {
    checkElementIndex(index);
    return (T) elementAt(index);
  }

  @Override
  public T set(final int index, final T element) {
    final T previous = get(index);
    put(index, element);
    return previous;
  }

  @Override
  public void add(final int index, final T element) {
    checkPositionIndex(index);
    checkAdditionalSize(1);
    ensureRows(size + 1);
    for (int i = size; i > index; i--) {
      put(i, elementAt(i - 1));
    }
    put(index, element);
    size++;
    modCount++;
  }

  @Override
  public T remove(final int index) {
    final T previous = get(index);
    for (int i = index; i < size - 1; i++) {
      put(i, elementAt(i + 1));
    }
    put(--size, null);
    modCount++;
    return previous;
  }

  @Override
  protected void removeRange(final int fromIndex, final int toIndex) {
    if (fromIndex < 0 || toIndex > size || fromIndex > toIndex) {
      throw new IndexOutOfBoundsException();
    }
    final int removed = toIndex - fromIndex;
    if (removed == 0) {
      return;
    }
    int destination = fromIndex;
    int source = toIndex;
    while (source < size) {
      final int destinationSlot = slotOf(destination);
      final int sourceSlot = slotOf(source);
      final int count =
          Math.min(
              size - source, Math.min(sizePerArray - destinationSlot, sizePerArray - sourceSlot));
      System.arraycopy(
          elements[rowOf(source)],
          sourceSlot,
          elements[rowOf(destination)],
          destinationSlot,
          count);
      destination += count;
      source += count;
    }
    for (int index = size - removed; index < size; ) {
      final int slot = slotOf(index);
      final int count = Math.min(size - index, sizePerArray - slot);
      Arrays.fill(elements[rowOf(index)], slot, slot + count, null);
      index += count;
    }
    size -= removed;
    modCount++;
  }

  @Override
  public boolean addAll(final Collection<? extends T> collection) {
    return addAll(size, collection);
  }

  @Override
  public boolean addAll(final int index, final Collection<? extends T> collection) {
    checkPositionIndex(index);
    final Object[] additions = collection.toArray();
    if (additions.length == 0) {
      return false;
    }
    checkAdditionalSize(additions.length);
    ensureRows(size + additions.length);
    for (int i = size - 1; i >= index; i--) {
      put(i + additions.length, elementAt(i));
    }
    for (int i = 0; i < additions.length; i++) {
      put(index + i, additions[i]);
    }
    size += additions.length;
    modCount++;
    return true;
  }

  /**
   * Appends elements in iteration order without copying the source into a temporary array. The
   * source may be this list or one of its views, but must not modify this list during iteration. If
   * the element count does not match or iteration fails, the list's contents are unchanged.
   *
   * @param collection the source of the elements to append
   * @param sizeToAdd the exact number of elements the source iterator must produce
   * @return {@code true} if any elements were appended
   * @throws IllegalArgumentException if {@code sizeToAdd} is negative or does not match the
   *     iterator
   * @throws IllegalStateException if the requested addition exceeds the list's maximum size
   * @throws NullPointerException if {@code collection} is null
   */
  public boolean addAllOptimised(final Collection<? extends T> collection, final int sizeToAdd) {
    if (sizeToAdd < 0) {
      throw new IllegalArgumentException("sizeToAdd must be non-negative");
    }
    checkAdditionalSize(sizeToAdd);
    final int newSize = size + sizeToAdd;
    final Iterator<? extends T> iterator = collection.iterator();
    if (sizeToAdd > 0) {
      ensureRows(newSize);
    }

    // Keep staged elements beyond the visible list until the source has been fully read.
    int writeIndex = size;
    try {
      while (writeIndex < newSize && iterator.hasNext()) {
        put(writeIndex, iterator.next());
        writeIndex++;
      }
      if (writeIndex != newSize || iterator.hasNext()) {
        throw new IllegalArgumentException("sizeToAdd does not match the source element count");
      }
      size = newSize;
    } finally {
      while (writeIndex > size) {
        put(--writeIndex, null);
      }
    }

    if (sizeToAdd == 0) {
      return false;
    }
    modCount++;
    return true;
  }

  /** Releases unused backing rows and outer-array slots without changing the list's elements. */
  public void trimToSize() {
    final int rows = size == 0 ? 0 : rowOf(size - 1) + 1;
    if (rows != elements.length) {
      elements = rows == 0 ? EMPTY : Arrays.copyOf(elements, rows);
    }
  }

  private Object elementAt(final int index) {
    return elements[rowOf(index)][slotOf(index)];
  }

  private void put(final int index, final Object value) {
    elements[rowOf(index)][slotOf(index)] = value;
  }

  private int rowOf(final int index) {
    return segmentShift != NON_POWER_OF_TWO ? index >> segmentShift : index / sizePerArray;
  }

  private int slotOf(final int index) {
    return segmentShift != NON_POWER_OF_TWO ? index & segmentMask : index % sizePerArray;
  }

  private void checkElementIndex(final int index) {
    if (index < 0 || index >= size) {
      throw new IndexOutOfBoundsException("index: " + index + ", size: " + size);
    }
  }

  private void checkPositionIndex(final int index) {
    if (index < 0 || index > size) {
      throw new IndexOutOfBoundsException("index: " + index + ", size: " + size);
    }
  }

  private void checkAdditionalSize(final int count) {
    if (count > Integer.MAX_VALUE - size || (maxSize >= 0 && count > maxSize - size)) {
      throw new IllegalStateException("List is full");
    }
  }

  private void ensureRows(final int requiredSize) {
    final int rows = rowOf(requiredSize - 1) + 1;
    if (rows > elements.length) {
      final long growth = (long) elements.length + (elements.length >> 1) + 1;
      elements = Arrays.copyOf(elements, (int) Math.min(Integer.MAX_VALUE, Math.max(rows, growth)));
    }
    for (int i = size == 0 ? 0 : rowOf(size - 1); i < rows; i++) {
      if (elements[i] == null) {
        elements[i] = new Object[sizePerArray];
      }
    }
  }

  private final class SegmentIterator implements Iterator<T> {
    private int expectedModCount = modCount;
    private int nextIndex;
    private int row;
    private int slot;
    private Object[] segment = size == 0 ? null : elements[0];
    private boolean canRemove;

    @Override
    public boolean hasNext() {
      return nextIndex != size;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T next() {
      checkForCoModification();
      if (!hasNext()) {
        throw new NoSuchElementException();
      }
      if (slot == sizePerArray) {
        segment = elements[++row];
        slot = 0;
      }
      final T element = (T) segment[slot++];
      nextIndex++;
      canRemove = true;
      return element;
    }

    @Override
    public void remove() {
      if (!canRemove) {
        throw new IllegalStateException();
      }
      checkForCoModification();
      SegmentedArrayList.this.remove(nextIndex - 1);
      // The next element shifted into the slot of the removed element.
      nextIndex--;
      slot--;
      canRemove = false;
      expectedModCount = modCount;
    }

    private void checkForCoModification() {
      if (expectedModCount != modCount) {
        throw new ConcurrentModificationException();
      }
    }
  }
}
