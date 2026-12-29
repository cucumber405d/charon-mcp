package de.ibikus.appa.charon.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Architecture rules of the current single module. They become module boundaries (api, core, capabilities)
 * in stage 2 of the improvement plan.
 */
@AnalyzeClasses(packages = "de.ibikus.appa.charon", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	private static final String ROOT = "de.ibikus.appa.charon";

	@ArchTest
	static final ArchRule controllerIsTheOutermostLayer = noClasses()
			.that().resideOutsideOfPackage(ROOT + ".controller..")
			.should().dependOnClassesThat().resideInAPackage(ROOT + ".controller..")
			.because("nothing may depend on the HTTP layer");

	@ArchTest
	static final ArchRule sandboxKnowsOnlyItsConfigurationAndErrors = noClasses()
			.that().resideInAPackage(ROOT + ".sandbox..")
			.should().dependOnClassesThat().resideInAnyPackage(ROOT + ".service..", ROOT + ".tools..",
					ROOT + ".controller..", ROOT + ".security..", ROOT + ".auth..", ROOT + ".dto..")
			.because("the sandbox is the lowest layer of the file capability");

	@ArchTest
	static final ArchRule errorAndDtoAreLeaves = noClasses()
			.that().resideInAnyPackage(ROOT + ".error..", ROOT + ".dto..")
			.should().dependOnClassesThat(describe("other Charon classes",
					(JavaClass c) -> c.getPackageName().startsWith(ROOT)
							&& !c.getPackageName().startsWith(ROOT + ".error")
							&& !c.getPackageName().startsWith(ROOT + ".dto")));

	@ArchTest
	static final ArchRule securityIsIndependentOfCapabilities = noClasses()
			.that().resideInAnyPackage(ROOT + ".security..", ROOT + ".auth..")
			.should().dependOnClassesThat().resideInAnyPackage(ROOT + ".service..", ROOT + ".tools..",
					ROOT + ".sandbox..", ROOT + ".controller..");

	/**
	 * Known cycle: the tool fs.list_resources (tools.impl) uses ResourceService (service), and ToolService
	 * (service) knows the tool interface (tools). It disappears with the SPI in stage 2.
	 */
	@ArchTest
	static final ArchRule noCyclesBetweenPackages = slices().matching(ROOT + ".(*)..")
			.should().beFreeOfCycles()
			.ignoreDependency(describe("fs.list_resources tool", (JavaClass c) -> c.getSimpleName().equals("ListResourcesTool")),
					describe("ResourceService", (JavaClass c) -> c.getSimpleName().equals("ResourceService")));

	@ArchTest
	static final ArchRule noStandardStreams = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

	@ArchTest
	static final ArchRule noJavaUtilLogging = NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

	@ArchTest
	static final ArchRule noFieldInjection = NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

	@ArchTest
	static final ArchRule noGenericExceptions = NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
}
