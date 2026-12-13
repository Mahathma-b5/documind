package com.documind.chat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

final class SseBodies {

	private SseBodies() {
	}

	static String read(MockMvc mockMvc, ResultActions actions) throws Exception {
		MvcResult result = actions.andReturn();
		if (result.getRequest().isAsyncStarted()) {
			result = mockMvc.perform(asyncDispatch(result)).andReturn();
		}
		return result.getResponse().getContentAsString();
	}
}
