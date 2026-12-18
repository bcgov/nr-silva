window.global ||= window;
import React from "react";
import "./index.css";
import { ClassPrefix, FeatureFlags } from "@carbon/react";
import App from "./App";
import { ThemePreference } from "./utils/ThemePreference";
import { createRoot } from "react-dom/client";
import { AuthProvider } from "./contexts/AuthProvider";
import ToastProvider from "./contexts/ToastProvider";
import { PreferenceProvider } from "@/contexts/PreferenceProvider";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { queryClientConfig } from "./constants/tanstackConfig";
import { CARBON_CLASS_PREFIX } from "./constants";

const queryClient = new QueryClient(queryClientConfig);
const container: HTMLElement | null = document.getElementById("root");
if (container) {
  const root = createRoot(container);

  root.render(
    <React.StrictMode>
      <ClassPrefix prefix={CARBON_CLASS_PREFIX}>
        {/* Popovers use fixed positioning so tooltips are not clipped by scrolling containers such as tables */}
        <FeatureFlags enableV12DynamicFloatingStyles>
          <AuthProvider onIdentityChange={() => queryClient.clear()}>
            <QueryClientProvider client={queryClient}>
              <ToastProvider>
                <PreferenceProvider>
                  <ThemePreference>
                    <App />
                  </ThemePreference>
                </PreferenceProvider>
              </ToastProvider>
            </QueryClientProvider>
          </AuthProvider>
        </FeatureFlags>
      </ClassPrefix>
    </React.StrictMode>,
  );
}
