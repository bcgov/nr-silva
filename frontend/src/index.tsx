window.global ||= window;
import React from "react";
import "./index.css";
import { ClassPrefix, FeatureFlags } from "@carbon/react";
import App from "./App";
import { ThemePreference } from "./utils/ThemePreference";
import { createRoot } from "react-dom/client";
import { Amplify } from "aws-amplify";
import amplifyconfig from "./amplifyconfiguration";
import { CookieStorage } from "aws-amplify/utils";
import { cognitoUserPoolsTokenProvider } from "aws-amplify/auth/cognito";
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

  // @ts-ignore
  Amplify.configure(amplifyconfig);
  cognitoUserPoolsTokenProvider.setKeyValueStorage(new CookieStorage());

  root.render(
    <React.StrictMode>
      <ClassPrefix prefix={CARBON_CLASS_PREFIX}>
        {/* Popovers use fixed positioning so tooltips are not clipped by scrolling containers such as tables */}
        <FeatureFlags enableV12DynamicFloatingStyles>
          <AuthProvider>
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
