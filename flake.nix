{
  description = "blud, an unofficial native app for T3 Code";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs =
    { self, nixpkgs }:
    let
      system = "x86_64-linux";
      pkgs = nixpkgs.legacyPackages.${system};
    in
    {
      packages.${system} = {
        blud = pkgs.callPackage ./nix/package.nix { };
        default = self.packages.${system}.blud;
      };

      overlays.default = final: _prev: {
        blud = final.callPackage ./nix/package.nix { };
      };
    };
}
