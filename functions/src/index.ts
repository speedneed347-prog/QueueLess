import { initializeApp } from "firebase-admin/app";

initializeApp();

export { createToken, transitionTokenStatus } from "./booking/createToken";
