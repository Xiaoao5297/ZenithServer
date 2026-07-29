package com.xiaoao5297.zenith_server.exception;

public class ABINotSupportedException extends RuntimeException
{
	public String binaryName;
	
	public ABINotSupportedException(String binaryName)
	{
		this.binaryName=binaryName;
	}
}
