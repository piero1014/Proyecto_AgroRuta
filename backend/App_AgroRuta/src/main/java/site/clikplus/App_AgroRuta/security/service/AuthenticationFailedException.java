package site.clikplus.App_AgroRuta.security.service;

/** Credenciales invalidas o cuenta deshabilitada. Se traduce a HTTP 401 sin revelar cual de los casos fue. */
public class AuthenticationFailedException extends RuntimeException {

    public AuthenticationFailedException() {
        super("Usuario o contrasena incorrectos");
    }
}
