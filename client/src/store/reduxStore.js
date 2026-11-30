import { configureStore } from "@reduxjs/toolkit";
import { rootReducer } from "./rootReducer";

export const reduxStore = configureStore({
  reducer: rootReducer,
  // The Explorer and dashboards cache thousands of documents in the store. RTK's dev-only
  // serializability + immutability checks deep-scan that large state on every dispatch, which is
  // slow (>32ms) and floods the console with "SerializableStateInvariantMiddleware took …ms"
  // warnings. The cached data is plain JSON, so those checks add no value here — disable them.
  // (They only ever run in development; production builds never include them.)
  middleware: (getDefaultMiddleware) =>
    getDefaultMiddleware({ serializableCheck: false, immutableCheck: false }),
});
