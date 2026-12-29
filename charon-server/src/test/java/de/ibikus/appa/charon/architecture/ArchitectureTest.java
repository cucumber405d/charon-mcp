package de.ibikus.appa.charon.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Architecture rules across all modules. Maven already enforces most of them; these also cover what is one module. */
@AnalyzeClasses(packages = "de.ibikus.appa.charon", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	private static final String ROOT = "de.ibikus.appa.charon";

	@ArchTest
	static final ArchRule transportKnowsOnlyTheEngine = noClasses()
			.that().resideInAPackage(ROOT + ".transport..")
			.should().dependOnClassesThat().resideInAnyPackage(ROOT + ".capability..", ROOT + ".prompt..",
					ROOT + ".sandbox..", ROOT + ".config..", ROOT + ".security..", ROOT + ".autoconfigure..");

	@ArchTest
	static final ArchRule apiIsPlainJava = classes()
			.that().resideInAPackage(ROOT + ".api..")
			.should().onlyDependOnClassesThat().resideInAnyPackage(ROOT + ".api..", "java..", "com.fasterxml.jackson.annotation..")
			.because("a capability must not inherit any framework from the SPI");

	@ArchTest
	static final ArchRule coreKnowsNeitherSpringNorTheServer = noClasses()
			.that().resideInAPackage(ROOT + ".core..")
			.should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.servlet..", ROOT + ".transport..",
					ROOT + ".capability..", ROOT + ".prompt..", ROOT + ".sandbox..", ROOT + ".config..");

	@ArchTest
	static final ArchRule capabilitiesSeeOnlyTheSpi = noClasses()
			.that().resideInAnyPackage(ROOT + ".capability..", ROOT + ".sandbox..")
			.should().dependOnClassesThat().resideInAnyPackage(ROOT + ".core..", ROOT + ".prompt..",
					ROOT + ".transport..", ROOT + ".security..", ROOT + ".autoconfigure..");

	@ArchTest
	static final ArchRule reusableModulesDoNotKnowTheServer = noClasses()
			.that().resideInAnyPackage(ROOT + ".security..", ROOT + ".autoconfigure..")
			.should().dependOnClassesThat().resideInAnyPackage(ROOT + ".capability..", ROOT + ".prompt..",
					ROOT + ".sandbox..", ROOT + ".config..");

	@ArchTest
	static final ArchRule noCyclesBetweenPackages = slices().matching(ROOT + ".(*)..").should().beFreeOfCycles();

	@ArchTest
	static final ArchRule noCyclesInCore = slices().matching(ROOT + ".core.(*)..").should().beFreeOfCycles();

	@ArchTest
	static final ArchRule noStandardStreams = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

	@ArchTest
	static final ArchRule noJavaUtilLogging = NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

	@ArchTest
	static final ArchRule noFieldInjection = NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

	@ArchTest
	static final ArchRule noGenericExceptions = NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
}
