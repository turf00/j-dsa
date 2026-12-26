GRADLE := ./gradlew

JMH_PROFILERS ?=
JMH_MODE ?=
JMH_TIME_UNIT ?=
JMH_FORKS ?=
JMH_ITERATIONS ?=
JMH_WARMUP_ITERATIONS ?=

JMH_ARGS := $(if $(JMH_PROFILERS),-PjmhProfilers=$(JMH_PROFILERS))
JMH_ARGS += $(if $(JMH_MODE),-PjmhMode=$(JMH_MODE))
JMH_ARGS += $(if $(JMH_TIME_UNIT),-PjmhTimeUnit=$(JMH_TIME_UNIT))
JMH_ARGS += $(if $(JMH_FORKS),-PjmhForks=$(JMH_FORKS))
JMH_ARGS += $(if $(JMH_ITERATIONS),-PjmhIterations=$(JMH_ITERATIONS))
JMH_ARGS += $(if $(JMH_WARMUP_ITERATIONS),-PjmhWarmupIterations=$(JMH_WARMUP_ITERATIONS))

.DEFAULT_GOAL := help

.PHONY: help build check clean format format-check jmh jmh-classes run test

help:
	@printf '%s\n' 'Available targets:'
	@printf '  %-14s %s\n' 'build' 'Assemble and verify the project'
	@printf '  %-14s %s\n' 'check' 'Run tests, Checkstyle, and formatting checks'
	@printf '  %-14s %s\n' 'clean' 'Remove build outputs'
	@printf '  %-14s %s\n' 'format' 'Apply Spotless formatting'
	@printf '  %-14s %s\n' 'format-check' 'Check Spotless formatting'
	@printf '  %-14s %s\n' 'jmh' 'Run JMH benchmarks'
	@printf '  %-14s %s\n' 'jmh-classes' 'Compile JMH benchmark classes'
	@printf '  %-14s %s\n' 'run' 'Run the sample application'
	@printf '  %-14s %s\n' 'test' 'Run unit tests'

build:
	$(GRADLE) build

check:
	$(GRADLE) check

clean:
	$(GRADLE) clean

format:
	$(GRADLE) spotlessApply

format-check:
	$(GRADLE) spotlessCheck

jmh:
	$(GRADLE) jmh $(JMH_ARGS)

jmh-classes:
	$(GRADLE) jmhClasses

run:
	$(GRADLE) run

test:
	$(GRADLE) test
