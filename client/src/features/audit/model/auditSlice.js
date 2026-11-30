import { createSlice } from "@reduxjs/toolkit";

const initialState = {
  entries: [],
};

const auditSlice = createSlice({
  name: "audit",
  initialState,
  reducers: {
    auditEntryAdded(state, action) {
      state.entries.unshift(action.payload);
      if (state.entries.length > 200) state.entries.pop();
    },
  },
});

export const { auditEntryAdded } = auditSlice.actions;
export const auditReducer = auditSlice.reducer;
