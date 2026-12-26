# j-dsa: Data Structures and Algorithms in Java

A Java 25 repository for implementing, testing, and benchmarking data structures and algorithms.

## Implementations

- [`SegmentedArrayList`](src/main/java/com/turf00/collections/SegmentedArrayList.java) is a mutable list backed by fixed-size array segments. It allocates new segments as needed when the list grows. See its [unit tests](src/test/java/com/turf00/collections/SegmentedArrayListTest.java) and [JMH benchmarks](src/jmh/java/com/turf00/collections/SegmentedArrayListBenchmark.java).

## Build and test

Use the checked-in Gradle wrapper; no system Gradle installation is required. If a Java 25 JDK is not installed, Gradle can provision the toolchain through Foojay.

```sh
./gradlew build          # Assemble and run all checks
./gradlew test           # Run unit tests and generate coverage reports
./gradlew check          # Run tests, Checkstyle, and Spotless checks
./gradlew spotlessApply  # Apply formatting fixes
```

The same commands are available through `make build`, `make test`, `make check`, and `make format`. [GitHub Actions](.github/workflows/ci.yml) runs the build on pull requests and pushes to `main`.

### Configuration cache

Gradle saves the configured task graph in `.gradle/configuration-cache/`. Repeating the same task request with unchanged configuration inputs skips project configuration. The first run pays the cost of saving the entry, and changes to inputs such as build scripts or Gradle properties trigger a fresh configuration.

This cache saves configuration work; tasks still run when their inputs require it. The current CI workflow does not persist this project-local cache between jobs. To bypass it for a run, use `./gradlew build --no-configuration-cache`.

### Coverage

JaCoCo generates reports at `build/reports/jacoco/test/html/index.html` (HTML) and `build/reports/jacoco/test/jacocoTestReport.xml` (XML). Run `./gradlew jacocoTestReport` to generate them directly.

## Benchmarks

Run `./gradlew jmh` or `make jmh` to run all benchmarks. [`SegmentedArrayListBenchmark`](src/jmh/java/com/turf00/collections/SegmentedArrayListBenchmark.java) compares `SegmentedArrayList` with `java.util.ArrayList`:

- `grow*` starts with empty lists and appends the same preallocated object through multiple storage expansions. Compare `gc.alloc.rate.norm` (`B/op`) at the same size for total bytes allocated while building one list, including discarded backing arrays.
- `iterate*` traverses prebuilt lists with their standard iterators and returns a checksum. Compare `Score` at the same size for the time to traverse one list. The segmented list uses 1,024 slots per segment in both workloads.

[`SegmentSizeBenchmark`](src/jmh/java/com/turf00/collections/SegmentSizeBenchmark.java) compares 1,000- and 1,024-slot segments at the same list sizes. To run just this comparison with Java 25:

```sh
./gradlew jmhJar
java -jar build/libs/j-dsa-0.1.0-SNAPSHOT-jmh.jar SegmentSizeBenchmark \
  -bm avgt -prof gc -tu ns -f 2 -wi 3 -i 5 -w 1s -r 1s
```

- `grow`: compare `gc.alloc.rate.norm` for bytes allocated per list, including discarded backing arrays during growth. This measures total allocation, not retained heap size.
- `randomGet`: compare `Score` for time per indexed read. Both segment sizes use the same precomputed index sequence at each list size.

The Gradle `jmh` task defaults to average time with the GC profiler and microseconds as the time unit, producing `us/op` output. These defaults can be changed with Gradle properties:

```sh
./gradlew jmh \
  -PjmhProfilers=gc \
  -PjmhMode=thrpt \
  -PjmhTimeUnit=us \
  -PjmhForks=1 \
  -PjmhIterations=1 \
  -PjmhWarmupIterations=1
```

The Make target accepts matching variables:

```sh
make jmh JMH_PROFILERS=gc JMH_MODE=thrpt JMH_TIME_UNIT=us JMH_FORKS=1 JMH_ITERATIONS=1 JMH_WARMUP_ITERATIONS=1
```
