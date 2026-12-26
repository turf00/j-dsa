# template-j25

Base Java application template for building other Java project templates.

## Requirements

- Java 25.
- The checked-in Gradle Wrapper. A system Gradle installation is not required.
- Gradle can provision a Java 25 toolchain through the Foojay resolver when a local JDK 25 is not already installed.

## Commands

```sh
./gradlew run
./gradlew test
./gradlew check
./gradlew jmh
./gradlew spotlessApply
```

The same workflow is also available through Make:

```sh
make run
make test
make check
make jmh
make format
```

`./gradlew check` runs tests, Checkstyle, and Spotless formatting checks. Formatting is fixed explicitly with `./gradlew spotlessApply`.
`./gradlew jmh` runs the [`SegmentedArrayList` benchmarks](src/jmh/java/com/turf00/collections/SegmentedArrayListBenchmark.java) against `java.util.ArrayList`.

- `grow*` starts with empty lists and appends the same preallocated object through multiple storage expansions. Compare `gc.alloc.rate.norm` (`B/op`) at the same size for total bytes allocated while building one list, including discarded backing arrays.
- `iterate*` traverses prebuilt lists with their standard iterators and returns a checksum. Compare `Score` at the same size for the time to traverse one list. The segmented list uses 1,024 slots per segment in both workloads.

Default JMH output uses average time with the GC profiler and microseconds as the time unit, producing `us/op` output. These defaults can be changed with Gradle properties:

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

## Template Replacement Points

- Project name: `template-j25` in `settings.gradle`, README content, and sample output.
- Group and package: `com.turf00.template`.
- Main class: `com.turf00.template.App`.
- Version: `0.1.0-SNAPSHOT`.

Derived templates should keep the Gradle Wrapper, Java toolchain, test stack, and verification lifecycle unless they intentionally replace those conventions.
