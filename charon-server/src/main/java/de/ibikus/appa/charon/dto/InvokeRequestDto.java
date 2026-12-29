package de.ibikus.appa.charon.dto;

import java.util.Map;

public class InvokeRequestDto {
	private Map<String, Object> input;

	public InvokeRequestDto() {
		// No-Args-Konstruktor
	}

	public Map<String, Object> getInput() {
		return input;
	}

	public void setInput(Map<String, Object> input) {
		this.input = input;
	}
}
